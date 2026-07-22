package com.realworld.financeback;

import java.sql.Types;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class LedgerTransactionService {
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public LedgerTransactionService(JdbcTemplate jdbcTemplate, PlatformTransactionManager transactionManager) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public LedgerTransactionResult executeLedgerTransaction(
            String bankId,
            String transactionType,
            String reason,
            UUID createdByUserUuid,
            List<LedgerLeg> legs
    ) {
        return executeLedgerTransaction(bankId, transactionType, reason, createdByUserUuid, null, legs);
    }

    public LedgerTransactionResult executeLedgerTransaction(
            String bankId,
            String transactionType,
            String reason,
            UUID createdByUserUuid,
            String idempotencyKey,
            List<LedgerLeg> legs
    ) {
        validateRequest(bankId, transactionType, reason, legs);
        List<LedgerLeg> mergedLegs = mergeLegs(legs);
        validateBalanced(mergedLegs);

        return transactionTemplate.execute(status -> {
            Map<UUID, FinanceAccountRow> accounts = lockAccounts(bankId, mergedLegs);
            UUID transactionId = insertTransaction(bankId, transactionType, reason, createdByUserUuid, idempotencyKey);

            for (LedgerLeg leg : mergedLegs) {
                FinanceAccountRow account = accounts.get(leg.accountId());
                long delta = leg.direction() == LedgerDirection.CREDIT ? leg.amountUnits() : -leg.amountUnits();
                long newBalance = Math.addExact(account.balanceUnits(), delta);
                if (newBalance < 0 && !account.allowNegativeBalance()) {
                    throw new IllegalArgumentException("Insufficient funds for account " + account.id());
                }

                insertEntry(transactionId, leg);
                updateBalance(account.id(), newBalance);
            }

            jdbcTemplate.update("""
                    update finance.ledger_transactions
                    set status = 'completed',
                        completed_at = now()
                    where id = ?
                    """, transactionId);

            return new LedgerTransactionResult(transactionId);
        });
    }

    public LedgerTransactionResult executeMintTransaction(
            String bankId,
            String transactionType,
            String reason,
            UUID createdByUserUuid,
            String idempotencyKey,
            List<LedgerLeg> legs
    ) {
        validateRequest(bankId, transactionType, reason, legs);
        List<LedgerLeg> mergedLegs = mergeLegs(legs);
        validateMint(mergedLegs);

        return transactionTemplate.execute(status -> {
            Map<UUID, FinanceAccountRow> accounts = lockAccounts(bankId, mergedLegs);
            UUID transactionId = insertTransaction(bankId, transactionType, reason, createdByUserUuid, idempotencyKey);

            for (LedgerLeg leg : mergedLegs) {
                FinanceAccountRow account = accounts.get(leg.accountId());
                long newBalance = Math.addExact(account.balanceUnits(), leg.amountUnits());

                insertEntry(transactionId, leg);
                updateBalance(account.id(), newBalance);
            }

            jdbcTemplate.update("""
                    update finance.ledger_transactions
                    set status = 'completed',
                        completed_at = now()
                    where id = ?
                    """, transactionId);

            return new LedgerTransactionResult(transactionId);
        });
    }

    public long balanceOf(UUID accountId) {
        Long balance = jdbcTemplate.queryForObject(
                "select balance_units from finance.accounts where id = ?",
                Long.class,
                accountId
        );
        return balance == null ? 0 : balance;
    }

    public Optional<FinanceAccountRow> findAccount(String bankId, UUID ownerUuid, String accountType) {
        return jdbcTemplate.query("""
                select id, bank_id, owner_uuid, account_type, balance_units, allow_negative_balance
                from finance.accounts
                where bank_id = ?
                  and owner_uuid = ?
                  and account_type = ?
                """, accountRowMapper(), bankId, ownerUuid, accountType).stream().findFirst();
    }

    public Optional<FinanceAccountRow> findAccountWithoutOwner(String bankId, String accountType) {
        return jdbcTemplate.query("""
                select id, bank_id, owner_uuid, account_type, balance_units, allow_negative_balance
                from finance.accounts
                where bank_id = ?
                  and owner_uuid is null
                  and account_type = ?
                """, accountRowMapper(), bankId, accountType).stream().findFirst();
    }

    public FinanceAccountRow createAccount(
            String bankId,
            UUID ownerUuid,
            String accountType,
            long balanceUnits,
            boolean allowNegativeBalance
    ) {
        return jdbcTemplate.queryForObject("""
                insert into finance.accounts (
                    bank_id, owner_uuid, account_type, balance_units, allow_negative_balance
                )
                values (?, ?, ?, ?, ?)
                returning id, bank_id, owner_uuid, account_type, balance_units, allow_negative_balance
                """, accountRowMapper(), bankId, ownerUuid, accountType, balanceUnits, allowNegativeBalance);
    }

    public FinanceAccountRow createAccountWithoutOwner(
            String bankId,
            String accountType,
            long balanceUnits,
            boolean allowNegativeBalance
    ) {
        return jdbcTemplate.queryForObject("""
                insert into finance.accounts (
                    bank_id, owner_uuid, account_type, balance_units, allow_negative_balance
                )
                values (?, null, ?, ?, ?)
                returning id, bank_id, owner_uuid, account_type, balance_units, allow_negative_balance
                """, accountRowMapper(), bankId, accountType, balanceUnits, allowNegativeBalance);
    }

    private void validateRequest(String bankId, String transactionType, String reason, List<LedgerLeg> legs) {
        if (bankId == null || bankId.isBlank()) {
            throw new IllegalArgumentException("bankId is required");
        }
        if (transactionType == null || transactionType.isBlank()) {
            throw new IllegalArgumentException("transactionType is required");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason is required");
        }
        if (legs == null || legs.isEmpty()) {
            throw new IllegalArgumentException("At least one ledger leg is required");
        }
        for (LedgerLeg leg : legs) {
            if (leg.accountId() == null) {
                throw new IllegalArgumentException("accountId is required");
            }
            if (leg.direction() == null) {
                throw new IllegalArgumentException("direction is required");
            }
            if (leg.amountUnits() <= 0) {
                throw new IllegalArgumentException("amountUnits must be greater than zero");
            }
        }
    }

    private List<LedgerLeg> mergeLegs(List<LedgerLeg> legs) {
        Map<LegKey, Long> merged = new LinkedHashMap<>();
        for (LedgerLeg leg : legs) {
            LegKey key = new LegKey(leg.accountId(), leg.direction());
            merged.merge(key, leg.amountUnits(), Math::addExact);
        }

        List<LedgerLeg> mergedLegs = new ArrayList<>();
        for (Map.Entry<LegKey, Long> entry : merged.entrySet()) {
            mergedLegs.add(new LedgerLeg(entry.getKey().accountId(), entry.getKey().direction(), entry.getValue()));
        }
        return mergedLegs;
    }

    private void validateBalanced(List<LedgerLeg> legs) {
        long debits = 0;
        long credits = 0;
        for (LedgerLeg leg : legs) {
            if (leg.direction() == LedgerDirection.DEBIT) {
                debits = Math.addExact(debits, leg.amountUnits());
            } else {
                credits = Math.addExact(credits, leg.amountUnits());
            }
        }
        if (debits != credits) {
            throw new IllegalArgumentException("Ledger transaction is not balanced");
        }
    }

    private void validateMint(List<LedgerLeg> legs) {
        for (LedgerLeg leg : legs) {
            if (leg.direction() != LedgerDirection.CREDIT) {
                throw new IllegalArgumentException("Mint transaction can only credit accounts");
            }
        }
    }

    private Map<UUID, FinanceAccountRow> lockAccounts(String bankId, List<LedgerLeg> legs) {
        List<UUID> accountIds = legs.stream()
                .map(LedgerLeg::accountId)
                .distinct()
                .sorted(Comparator.comparing(UUID::toString))
                .toList();

        Map<UUID, FinanceAccountRow> accounts = new LinkedHashMap<>();
        for (UUID accountId : accountIds) {
            FinanceAccountRow account = jdbcTemplate.query("""
                    select id, bank_id, owner_uuid, account_type, balance_units, allow_negative_balance
                    from finance.accounts
                    where id = ?
                    for update
                    """, accountRowMapper(), accountId).stream().findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Account not found: " + accountId));

            if (!bankId.equals(account.bankId())) {
                throw new IllegalArgumentException("Account " + accountId + " does not belong to bank " + bankId);
            }
            accounts.put(account.id(), account);
        }
        return accounts;
    }

    private UUID insertTransaction(
            String bankId,
            String transactionType,
            String reason,
            UUID createdByUserUuid,
            String idempotencyKey
    ) {
        return jdbcTemplate.queryForObject("""
                insert into finance.ledger_transactions (
                    bank_id, transaction_type, status, created_by_user_uuid, idempotency_key, reason
                )
                values (?, ?, 'pending', ?, ?, ?)
                returning id
                """,
                new Object[]{bankId, transactionType, createdByUserUuid, idempotencyKey, reason},
                new int[]{Types.VARCHAR, Types.VARCHAR, Types.OTHER, Types.VARCHAR, Types.VARCHAR},
                UUID.class
        );
    }

    private void insertEntry(UUID transactionId, LedgerLeg leg) {
        jdbcTemplate.update("""
                insert into finance.ledger_entries (
                    transaction_id, account_id, direction, amount_units
                )
                values (?, ?, ?, ?)
                """,
                new Object[]{
                        transactionId,
                        leg.accountId(),
                        leg.direction().databaseValue(),
                        leg.amountUnits()
                },
                new int[]{Types.OTHER, Types.OTHER, Types.VARCHAR, Types.BIGINT}
        );
    }

    private void updateBalance(UUID accountId, long newBalance) {
        jdbcTemplate.update("""
                update finance.accounts
                set balance_units = ?,
                    updated_at = now()
                where id = ?
                """,
                new Object[]{newBalance, accountId},
                new int[]{Types.BIGINT, Types.OTHER}
        );
    }

    private record LegKey(UUID accountId, LedgerDirection direction) {
    }

    private org.springframework.jdbc.core.RowMapper<FinanceAccountRow> accountRowMapper() {
        return (rs, rowNum) -> new FinanceAccountRow(
                rs.getObject("id", UUID.class),
                rs.getString("bank_id"),
                rs.getObject("owner_uuid", UUID.class),
                rs.getString("account_type"),
                rs.getLong("balance_units"),
                rs.getBoolean("allow_negative_balance")
        );
    }
}
