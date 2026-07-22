package com.realworld.financeback;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Types;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class LedgerTransactionServiceIntegrationTest {
    private final String bankId = "test-bank-" + UUID.randomUUID();

    @Autowired
    private LedgerTransactionService ledgerTransactionService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("""
                delete from finance.ledger_entries e
                using finance.ledger_transactions t
                where e.transaction_id = t.id
                  and t.bank_id = ?
                """, bankId);
        jdbcTemplate.update("delete from finance.ledger_transactions where bank_id = ?", bankId);
        jdbcTemplate.update("delete from finance.accounts where bank_id = ?", bankId);
    }

    @Test
    void buyerToSellerTransferSucceedsAndWritesLedger() {
        UUID buyer = createAccount("user", UUID.randomUUID(), 500, false);
        UUID seller = createAccount("user", UUID.randomUUID(), 100, false);

        LedgerTransactionResult result = ledgerTransactionService.executeLedgerTransaction(
                bankId,
                "sale",
                "test sale",
                UUID.randomUUID(),
                List.of(
                        new LedgerLeg(buyer, LedgerDirection.DEBIT, 125),
                        new LedgerLeg(seller, LedgerDirection.CREDIT, 125)
                )
        );

        assertEquals(375, balanceOf(buyer));
        assertEquals(225, balanceOf(seller));
        assertEquals("completed", transactionStatus(result.transactionId()));
        assertEquals(2, entryCount(result.transactionId()));
    }

    @Test
    void insufficientUserFundsRollsBackTransactionEntriesAndBalances() {
        UUID buyer = createAccount("user", UUID.randomUUID(), 50, false);
        UUID seller = createAccount("user", UUID.randomUUID(), 100, false);

        assertThrows(IllegalArgumentException.class, () -> ledgerTransactionService.executeLedgerTransaction(
                bankId,
                "sale",
                "test sale",
                UUID.randomUUID(),
                List.of(
                        new LedgerLeg(buyer, LedgerDirection.DEBIT, 125),
                        new LedgerLeg(seller, LedgerDirection.CREDIT, 125)
                )
        ));

        assertEquals(50, balanceOf(buyer));
        assertEquals(100, balanceOf(seller));
        assertEquals(0, transactionCount());
        assertEquals(0, allEntryCount());
    }

    @Test
    void centralBankAccountMintsBeforeSpending() {
        UUID centralBank = createAccount("central_bank", null, 0, false);
        UUID user = createAccount("user", UUID.randomUUID(), 0, false);

        ledgerTransactionService.executeMintTransaction(
                bankId,
                "central_bank_mint",
                "starting benefit mint",
                UUID.randomUUID(),
                "mint:" + user,
                List.of(new LedgerLeg(centralBank, LedgerDirection.CREDIT, 200))
        );
        ledgerTransactionService.executeLedgerTransaction(
                bankId,
                "registration_benefit",
                "starting benefit",
                UUID.randomUUID(),
                List.of(
                        new LedgerLeg(centralBank, LedgerDirection.DEBIT, 200),
                        new LedgerLeg(user, LedgerDirection.CREDIT, 200)
                )
        );

        assertEquals(0, balanceOf(centralBank));
        assertEquals(200, balanceOf(user));
    }

    @Test
    void centralBankAccountCannotGoNegativeWithoutMinting() {
        UUID centralBank = createAccount("central_bank", null, 0, false);
        UUID user = createAccount("user", UUID.randomUUID(), 0, false);

        assertThrows(IllegalArgumentException.class, () -> ledgerTransactionService.executeLedgerTransaction(
                bankId,
                "registration_benefit",
                "starting benefit",
                UUID.randomUUID(),
                List.of(
                        new LedgerLeg(centralBank, LedgerDirection.DEBIT, 200),
                        new LedgerLeg(user, LedgerDirection.CREDIT, 200)
                )
        ));

        assertEquals(0, balanceOf(centralBank));
        assertEquals(0, balanceOf(user));
        assertEquals(0, transactionCount());
    }

    @Test
    void userAccountCannotGoNegative() {
        UUID user = createAccount("user", UUID.randomUUID(), 0, false);
        UUID seller = createAccount("user", UUID.randomUUID(), 0, false);

        assertThrows(IllegalArgumentException.class, () -> ledgerTransactionService.executeLedgerTransaction(
                bankId,
                "sale",
                "test sale",
                UUID.randomUUID(),
                List.of(
                        new LedgerLeg(user, LedgerDirection.DEBIT, 1),
                        new LedgerLeg(seller, LedgerDirection.CREDIT, 1)
                )
        ));

        assertEquals(0, balanceOf(user));
        assertEquals(0, balanceOf(seller));
        assertEquals(0, transactionCount());
    }

    @Test
    void unbalancedTransactionIsRejectedBeforeWritingAnything() {
        UUID buyer = createAccount("user", UUID.randomUUID(), 500, false);
        UUID seller = createAccount("user", UUID.randomUUID(), 0, false);

        assertThrows(IllegalArgumentException.class, () -> ledgerTransactionService.executeLedgerTransaction(
                bankId,
                "sale",
                "bad sale",
                UUID.randomUUID(),
                List.of(
                        new LedgerLeg(buyer, LedgerDirection.DEBIT, 100),
                        new LedgerLeg(seller, LedgerDirection.CREDIT, 99)
                )
        ));

        assertEquals(500, balanceOf(buyer));
        assertEquals(0, balanceOf(seller));
        assertEquals(0, transactionCount());
    }

    @Test
    void duplicateOwnerAccountForSameBankAndTypeIsRejected() {
        UUID ownerUuid = UUID.randomUUID();
        createAccount("user", ownerUuid, 0, false);

        assertThrows(DataIntegrityViolationException.class, () -> createAccount("user", ownerUuid, 0, false));
    }

    @Test
    void accountCannotBeCreatedNegativeWithoutNegativePermission() {
        assertThrows(DataIntegrityViolationException.class, () -> createAccount("user", UUID.randomUUID(), -1, false));
    }

    private UUID createAccount(String accountType, UUID ownerUuid, long balanceUnits, boolean allowNegativeBalance) {
        return jdbcTemplate.queryForObject("""
                insert into finance.accounts (
                    bank_id, owner_uuid, account_type, balance_units, allow_negative_balance
                )
                values (?, ?, ?, ?, ?)
                returning id
                """,
                new Object[]{bankId, ownerUuid, accountType, balanceUnits, allowNegativeBalance},
                new int[]{Types.VARCHAR, Types.OTHER, Types.VARCHAR, Types.BIGINT, Types.BOOLEAN},
                UUID.class
        );
    }

    private long balanceOf(UUID accountId) {
        Long balance = jdbcTemplate.queryForObject(
                "select balance_units from finance.accounts where id = ?",
                Long.class,
                accountId
        );
        return balance == null ? 0 : balance;
    }

    private String transactionStatus(UUID transactionId) {
        return jdbcTemplate.queryForObject(
                "select status from finance.ledger_transactions where id = ?",
                String.class,
                transactionId
        );
    }

    private int entryCount(UUID transactionId) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from finance.ledger_entries where transaction_id = ?",
                Integer.class,
                transactionId
        );
        return count == null ? 0 : count;
    }

    private int transactionCount() {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from finance.ledger_transactions where bank_id = ?",
                Integer.class,
                bankId
        );
        return count == null ? 0 : count;
    }

    private int allEntryCount() {
        Integer count = jdbcTemplate.queryForObject("""
                select count(*)
                from finance.ledger_entries e
                join finance.ledger_transactions t on t.id = e.transaction_id
                where t.bank_id = ?
                """, Integer.class, bankId);
        return count == null ? 0 : count;
    }
}
