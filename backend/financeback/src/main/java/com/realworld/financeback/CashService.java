package com.realworld.financeback;

import java.sql.Types;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class CashService {
    private static final String USER_ACCOUNT_TYPE = "user";
    private static final String CASH_ACCOUNT_TYPE = "system";
    private static final String CASH_CREATE_TYPE = "cash_create";
    private static final String CASH_CLAIM_TYPE = "cash_claim";
    private static final String CASH_CHANGE_TYPE = "cash_change";
    private static final String CASH_DEPOSIT_TYPE = "cash_deposit";
    private static final String CASH_CONSOLIDATE_TYPE = "cash_consolidate";

    private final JdbcTemplate jdbcTemplate;
    private final LedgerTransactionService ledgerTransactionService;
    private final PhysicalCoinService physicalCoinService;
    private final TokenHasher tokenHasher;
    private final CashBarcodeService cashBarcodeService;
    private final TransactionTemplate transactionTemplate;

    public CashService(
            JdbcTemplate jdbcTemplate,
            LedgerTransactionService ledgerTransactionService,
            PhysicalCoinService physicalCoinService,
            TokenHasher tokenHasher,
            CashBarcodeService cashBarcodeService,
            PlatformTransactionManager transactionManager
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.ledgerTransactionService = ledgerTransactionService;
        this.physicalCoinService = physicalCoinService;
        this.tokenHasher = tokenHasher;
        this.cashBarcodeService = cashBarcodeService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public CashCreateResponse createCash(CashCreateRequest request) {
        return transactionTemplate.execute(status -> {
            FinanceAccountRow ownerAccount = ensureUserAccount(request.bankId(), request.ownerUuid());
            UUID cashNoteId = UUID.randomUUID();
            FinanceAccountRow cashAccount = ledgerTransactionService.createAccount(
                    request.bankId(),
                    cashNoteId,
                    CASH_ACCOUNT_TYPE,
                    0,
                    false
            );
            String cashCode = tokenHasher.newToken();

            insertCashNote(cashNoteId, request.bankId(), cashAccount.id(), cashCode, request.amountUnits());
            LedgerTransactionResult result = ledgerTransactionService.executeLedgerTransaction(
                    request.bankId(),
                    CASH_CREATE_TYPE,
                    "Create cash note",
                    request.createdByUserUuid(),
                    List.of(
                            new LedgerLeg(ownerAccount.id(), LedgerDirection.DEBIT, request.amountUnits()),
                            new LedgerLeg(cashAccount.id(), LedgerDirection.CREDIT, request.amountUnits())
                    )
            );
            markCashNoteCreated(cashNoteId, result.transactionId());
            physicalCoinService.moveActiveCoinsToCash(
                    request.ownerUuid(),
                    cashNoteId,
                    result.transactionId(),
                    request.amountUnits()
            );

            return new CashCreateResponse(
                    cashNoteId,
                    cashCode,
                    cashBarcodeService.qrPngDataUrl(cashCode),
                    request.amountUnits(),
                    request.amountUnits(),
                    result.transactionId(),
                    ledgerTransactionService.balanceOf(ownerAccount.id())
            );
        });
    }

    public CashClaimResponse claimCash(CashClaimRequest request) {
        return transactionTemplate.execute(status -> {
            CashNoteRow cashNote = findActiveCashNoteForUpdate(request.bankId(), request.cashCode());
            if (cashNote.remainingUnits() < request.amountUnits()) {
                throw new IllegalArgumentException("Cash note does not contain enough coins");
            }

            FinanceAccountRow sellerAccount = ensureUserAccount(request.bankId(), request.sellerOwnerUuid());
            LedgerTransactionResult claimResult = ledgerTransactionService.executeLedgerTransaction(
                    request.bankId(),
                    CASH_CLAIM_TYPE,
                    "Claim cash note",
                    request.createdByUserUuid(),
                    List.of(
                            new LedgerLeg(cashNote.accountId(), LedgerDirection.DEBIT, request.amountUnits()),
                            new LedgerLeg(sellerAccount.id(), LedgerDirection.CREDIT, request.amountUnits())
                    )
            );
            physicalCoinService.moveCashCoinsToActiveOwner(
                    cashNote.id(),
                    request.sellerOwnerUuid(),
                    claimResult.transactionId(),
                    request.amountUnits()
            );

            long changeUnits = cashNote.remainingUnits() - request.amountUnits();
            if (changeUnits == 0) {
                spendCashNote(cashNote.id(), claimResult.transactionId(), null);
                return new CashClaimResponse(
                        claimResult.transactionId(),
                        cashNote.id(),
                        request.amountUnits(),
                        ledgerTransactionService.balanceOf(sellerAccount.id()),
                        null,
                        null,
                        null,
                        0
                );
            }

            UUID changeNoteId = UUID.randomUUID();
            FinanceAccountRow changeAccount = ledgerTransactionService.createAccount(
                    request.bankId(),
                    changeNoteId,
                    CASH_ACCOUNT_TYPE,
                    0,
                    false
            );
            String changeCode = tokenHasher.newToken();
            insertCashNote(changeNoteId, request.bankId(), changeAccount.id(), changeCode, changeUnits);
            LedgerTransactionResult changeResult = ledgerTransactionService.executeLedgerTransaction(
                    request.bankId(),
                    CASH_CHANGE_TYPE,
                    "Issue cash change",
                    request.createdByUserUuid(),
                    List.of(
                            new LedgerLeg(cashNote.accountId(), LedgerDirection.DEBIT, changeUnits),
                            new LedgerLeg(changeAccount.id(), LedgerDirection.CREDIT, changeUnits)
                    )
            );
            markCashNoteCreated(changeNoteId, changeResult.transactionId());
            physicalCoinService.moveCashCoinsToCash(
                    cashNote.id(),
                    changeNoteId,
                    changeResult.transactionId(),
                    changeUnits
            );
            spendCashNote(cashNote.id(), changeResult.transactionId(), changeNoteId);

            return new CashClaimResponse(
                    claimResult.transactionId(),
                    cashNote.id(),
                    request.amountUnits(),
                    ledgerTransactionService.balanceOf(sellerAccount.id()),
                    changeNoteId,
                    changeCode,
                    cashBarcodeService.qrPngDataUrl(changeCode),
                    changeUnits
            );
        });
    }

    public CashDepositResponse depositCash(CashDepositRequest request) {
        return transactionTemplate.execute(status -> {
            CashNoteRow cashNote = findActiveCashNoteForUpdate(request.bankId(), request.cashCode());
            FinanceAccountRow ownerAccount = ensureUserAccount(request.bankId(), request.ownerUuid());

            LedgerTransactionResult depositResult = ledgerTransactionService.executeLedgerTransaction(
                    request.bankId(),
                    CASH_DEPOSIT_TYPE,
                    "Deposit cash note",
                    request.createdByUserUuid(),
                    List.of(
                            new LedgerLeg(cashNote.accountId(), LedgerDirection.DEBIT, cashNote.remainingUnits()),
                            new LedgerLeg(ownerAccount.id(), LedgerDirection.CREDIT, cashNote.remainingUnits())
                    )
            );
            physicalCoinService.moveCashCoinsToActiveOwner(
                    cashNote.id(),
                    request.ownerUuid(),
                    depositResult.transactionId(),
                    cashNote.remainingUnits()
            );
            spendCashNote(cashNote.id(), depositResult.transactionId(), null);

            return new CashDepositResponse(
                    depositResult.transactionId(),
                    cashNote.id(),
                    cashNote.remainingUnits(),
                    ledgerTransactionService.balanceOf(ownerAccount.id())
            );
        });
    }

    public CashConsolidateResponse consolidateCash(CashConsolidateRequest request) {
        return transactionTemplate.execute(status -> {
            Set<String> uniqueCodes = new HashSet<>(request.cashCodes());
            if (uniqueCodes.size() != request.cashCodes().size()) {
                throw new IllegalArgumentException("Cash note codes must be unique");
            }

            List<CashNoteRow> cashNotes = findActiveCashNotesForUpdate(request.bankId(), request.cashCodes());
            return consolidateCashNotes(
                    request.bankId(),
                    cashNotes,
                    request.createdByUserUuid(),
                    request.amountUnits()
            );
        });
    }

    public CashStatusResponse cashStatus(CashStatusRequest request) {
        List<CashStatusItemResponse> notes = request.cashCodes().stream()
                .map(cashCode -> findCashNote(request.bankId(), cashCode)
                        .map(row -> new CashStatusItemResponse(
                                cashCode,
                                row.id(),
                                row.amountUnits(),
                                row.remainingUnits(),
                                row.status()
                        ))
                        .orElseGet(() -> new CashStatusItemResponse(
                                cashCode,
                                null,
                                0,
                                0,
                                "missing"
                        )))
                .toList();
        return new CashStatusResponse(notes);
    }

    private FinanceAccountRow ensureUserAccount(String bankId, UUID ownerUuid) {
        return ledgerTransactionService.findAccount(bankId, ownerUuid, USER_ACCOUNT_TYPE)
                .orElseGet(() -> ledgerTransactionService.createAccount(bankId, ownerUuid, USER_ACCOUNT_TYPE, 0, false));
    }

    private void insertCashNote(UUID cashNoteId, String bankId, UUID accountId, String cashCode, long amountUnits) {
        jdbcTemplate.update("""
                insert into finance.cash_notes (
                    id, bank_id, account_id, code_hash, amount_units, remaining_units
                )
                values (?, ?, ?, ?, ?, ?)
                """,
                new Object[]{
                        cashNoteId,
                        bankId,
                        accountId,
                        tokenHasher.hash(cashCode),
                        amountUnits,
                        amountUnits
                },
                new int[]{Types.OTHER, Types.VARCHAR, Types.OTHER, Types.VARCHAR, Types.BIGINT, Types.BIGINT}
        );
    }

    private CashConsolidateResponse consolidateCashNotes(
            String bankId,
            List<CashNoteRow> cashNotes,
            UUID createdByUserUuid
    ) {
        long totalUnits = cashNotes.stream().mapToLong(CashNoteRow::remainingUnits).sum();
        return consolidateCashNotes(bankId, cashNotes, createdByUserUuid, totalUnits);
    }

    private CashConsolidateResponse consolidateCashNotes(
            String bankId,
            List<CashNoteRow> cashNotes,
            UUID createdByUserUuid,
            long targetUnits
    ) {
        long totalUnits = cashNotes.stream().mapToLong(CashNoteRow::remainingUnits).sum();
        if (targetUnits <= 0 || targetUnits > totalUnits) {
            throw new IllegalArgumentException("Cash notes do not contain enough coins");
        }
        long changeUnits = totalUnits - targetUnits;

        UUID consolidatedNoteId = UUID.randomUUID();
        FinanceAccountRow consolidatedAccount = ledgerTransactionService.createAccount(
                bankId,
                consolidatedNoteId,
                CASH_ACCOUNT_TYPE,
                0,
                false
        );
        String consolidatedCode = tokenHasher.newToken();
        insertCashNote(consolidatedNoteId, bankId, consolidatedAccount.id(), consolidatedCode, targetUnits);

        UUID changeNoteId = null;
        String changeCode = null;
        FinanceAccountRow changeAccount = null;
        if (changeUnits > 0) {
            changeNoteId = UUID.randomUUID();
            changeAccount = ledgerTransactionService.createAccount(
                    bankId,
                    changeNoteId,
                    CASH_ACCOUNT_TYPE,
                    0,
                    false
            );
            changeCode = tokenHasher.newToken();
            insertCashNote(changeNoteId, bankId, changeAccount.id(), changeCode, changeUnits);
        }

        List<LedgerLeg> legs = new ArrayList<>();
        for (CashNoteRow cashNote : cashNotes) {
            legs.add(new LedgerLeg(cashNote.accountId(), LedgerDirection.DEBIT, cashNote.remainingUnits()));
        }
        legs.add(new LedgerLeg(consolidatedAccount.id(), LedgerDirection.CREDIT, targetUnits));
        if (changeAccount != null) {
            legs.add(new LedgerLeg(changeAccount.id(), LedgerDirection.CREDIT, changeUnits));
        }

        LedgerTransactionResult consolidateResult = ledgerTransactionService.executeLedgerTransaction(
                bankId,
                CASH_CONSOLIDATE_TYPE,
                "Consolidate cash notes",
                createdByUserUuid,
                legs
        );
        markCashNoteCreated(consolidatedNoteId, consolidateResult.transactionId());
        if (changeNoteId != null) {
            markCashNoteCreated(changeNoteId, consolidateResult.transactionId());
        }

        List<UUID> spentCashNoteIds = new ArrayList<>();
        long remainingTargetUnits = targetUnits;
        for (CashNoteRow cashNote : cashNotes) {
            long noteUnits = cashNote.remainingUnits();
            long targetMoveUnits = Math.min(noteUnits, remainingTargetUnits);
            if (targetMoveUnits > 0) {
                physicalCoinService.moveCashCoinsToCash(
                        cashNote.id(),
                        consolidatedNoteId,
                        consolidateResult.transactionId(),
                        targetMoveUnits
                );
                remainingTargetUnits -= targetMoveUnits;
            }

            long changeMoveUnits = noteUnits - targetMoveUnits;
            if (changeMoveUnits > 0 && changeNoteId != null) {
                physicalCoinService.moveCashCoinsToCash(
                        cashNote.id(),
                        changeNoteId,
                        consolidateResult.transactionId(),
                        changeMoveUnits
                );
            }
            spendCashNote(cashNote.id(), consolidateResult.transactionId(), consolidatedNoteId);
            spentCashNoteIds.add(cashNote.id());
        }

        return new CashConsolidateResponse(
                consolidateResult.transactionId(),
                consolidatedNoteId,
                consolidatedCode,
                cashBarcodeService.qrPngDataUrl(consolidatedCode),
                targetUnits,
                changeNoteId,
                changeCode,
                changeCode == null ? null : cashBarcodeService.qrPngDataUrl(changeCode),
                changeUnits,
                spentCashNoteIds
        );
    }

    private CashNoteRow findActiveCashNoteForUpdate(String bankId, String cashCode) {
        return jdbcTemplate.query("""
                select id, bank_id, account_id, amount_units, remaining_units, status
                from finance.cash_notes
                where bank_id = ?
                  and code_hash = ?
                  and status = 'active'
                for update
                """, (rs, rowNum) -> new CashNoteRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("bank_id"),
                        rs.getObject("account_id", UUID.class),
                        rs.getLong("amount_units"),
                        rs.getLong("remaining_units"),
                        rs.getString("status")
                ), bankId, tokenHasher.hash(cashCode)).stream()
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Cash note not found"));
    }

    private List<CashNoteRow> findActiveCashNotesForUpdate(String bankId, List<String> cashCodes) {
        List<CashNoteRow> rows = new ArrayList<>();
        List<String> codeHashes = cashCodes.stream()
                .map(tokenHasher::hash)
                .sorted()
                .toList();

        for (String codeHash : codeHashes) {
            CashNoteRow row = jdbcTemplate.query("""
                    select id, bank_id, account_id, amount_units, remaining_units, status
                    from finance.cash_notes
                    where bank_id = ?
                      and code_hash = ?
                      and status = 'active'
                    for update
                    """, (rs, rowNum) -> new CashNoteRow(
                            rs.getObject("id", UUID.class),
                            rs.getString("bank_id"),
                            rs.getObject("account_id", UUID.class),
                            rs.getLong("amount_units"),
                            rs.getLong("remaining_units"),
                            rs.getString("status")
                    ), bankId, codeHash).stream()
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Cash note not found"));
            rows.add(row);
        }

        return rows;
    }

    private java.util.Optional<CashNoteRow> findCashNote(String bankId, String cashCode) {
        return jdbcTemplate.query("""
                select id, bank_id, account_id, amount_units, remaining_units, status
                from finance.cash_notes
                where bank_id = ?
                  and code_hash = ?
                """, (rs, rowNum) -> new CashNoteRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("bank_id"),
                        rs.getObject("account_id", UUID.class),
                        rs.getLong("amount_units"),
                        rs.getLong("remaining_units"),
                        rs.getString("status")
                ), bankId, tokenHasher.hash(cashCode)).stream()
                .findFirst();
    }

    private void markCashNoteCreated(UUID cashNoteId, UUID transactionId) {
        jdbcTemplate.update("""
                update finance.cash_notes
                set created_from_transaction_id = ?,
                    updated_at = now()
                where id = ?
                """,
                new Object[]{transactionId, cashNoteId},
                new int[]{Types.OTHER, Types.OTHER}
        );
    }

    private void spendCashNote(UUID cashNoteId, UUID transactionId, UUID replacedByCashNoteId) {
        jdbcTemplate.update("""
                update finance.cash_notes
                set status = 'spent',
                    remaining_units = 0,
                    spent_in_transaction_id = ?,
                    replaced_by_cash_note_id = ?,
                    updated_at = now()
                where id = ?
                """,
                new Object[]{transactionId, replacedByCashNoteId, cashNoteId},
                new int[]{Types.OTHER, Types.OTHER, Types.OTHER}
        );
    }
}
