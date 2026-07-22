package com.realworld.financeback;

import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class BenefitService {
    private static final String CENTRAL_BANK_ACCOUNT_TYPE = "central_bank";
    private static final String USER_ACCOUNT_TYPE = "user";
    private static final String RESIDENTIAL_WELCOME_PACKAGE_TYPE = "residential_welcome_package";
    private static final String RESIDENTIAL_WELCOME_PACKAGE_REASON = "Residential welcome package";
    private static final String CENTRAL_BANK_MINT_TYPE = "central_bank_mint";
    private static final String CENTRAL_BANK_MINT_REASON = "Central bank mint for residential welcome package";
    private static final String RESIDENTIAL_WELCOME_PACKAGE_RECLAIM_TYPE = "residential_welcome_package_reclaim";
    private static final String RESIDENTIAL_WELCOME_PACKAGE_RECLAIM_REASON = "Residential welcome package reclaimed on account deletion";
    private static final String ADMIN_CENTRAL_BANK_GRANT_TYPE = "admin_central_bank_grant";
    private static final String ADMIN_CENTRAL_BANK_GRANT_REASON = "Super-admin central bank grant";
    private static final String ADMIN_CENTRAL_BANK_GRANT_MINT_REASON = "Central bank mint for super-admin grant";

    private final JdbcTemplate jdbcTemplate;
    private final LedgerTransactionService ledgerTransactionService;
    private final PhysicalCoinService physicalCoinService;
    private final TransactionTemplate transactionTemplate;
    private final UUID centralBankOwnerUuid;
    private final long residentialWelcomePackageUnits;

    public BenefitService(
            JdbcTemplate jdbcTemplate,
            LedgerTransactionService ledgerTransactionService,
            PhysicalCoinService physicalCoinService,
            PlatformTransactionManager transactionManager,
            @Value("${finance.central-bank-owner-uuid}") UUID centralBankOwnerUuid,
            @Value("${finance.residential-welcome-package-units}") long residentialWelcomePackageUnits
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.ledgerTransactionService = ledgerTransactionService;
        this.physicalCoinService = physicalCoinService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.centralBankOwnerUuid = centralBankOwnerUuid;
        this.residentialWelcomePackageUnits = residentialWelcomePackageUnits;
    }

    public FinanceAccountSummaryResponse grantResidentialWelcomePackage(
            String bankId,
            UUID userUuid,
            UUID createdByUserUuid
    ) {
        if (bankId == null || bankId.isBlank()) {
            throw new IllegalArgumentException("bankId is required");
        }
        if (userUuid == null) {
            throw new IllegalArgumentException("userUuid is required");
        }

        return transactionTemplate.execute(status -> {
            FinanceAccountRow userAccount = ensureUserAccount(bankId, userUuid);
            ensureCentralBankAccount(bankId);

            String idempotencyKey = residentialWelcomePackageKey(userUuid);
            if (!hasResidentialWelcomePackage(bankId, userUuid)) {
                FinanceAccountRow centralBankAccount = ensureCentralBankAccount(bankId);
                mintCentralBankShortfall(
                        bankId,
                        centralBankAccount,
                        residentialWelcomePackageUnits,
                        createdByUserUuid,
                        residentialWelcomePackageMintKey(userUuid),
                        CENTRAL_BANK_MINT_REASON
                );
                LedgerTransactionResult welcomePackageTransaction = ledgerTransactionService.executeLedgerTransaction(
                        bankId,
                        RESIDENTIAL_WELCOME_PACKAGE_TYPE,
                        RESIDENTIAL_WELCOME_PACKAGE_REASON,
                        createdByUserUuid,
                        idempotencyKey,
                        List.of(
                                new LedgerLeg(centralBankAccount.id(), LedgerDirection.DEBIT, residentialWelcomePackageUnits),
                                new LedgerLeg(userAccount.id(), LedgerDirection.CREDIT, residentialWelcomePackageUnits)
                        )
                );
                physicalCoinService.transferActiveCoins(
                        centralBankOwnerUuid,
                        userUuid,
                        welcomePackageTransaction.transactionId(),
                        residentialWelcomePackageUnits
                );
            } else {
                backfillPhysicalWelcomePackageCoins(bankId, userUuid);
            }

            return summary(bankId, userUuid);
        });
    }

    public FinanceAccountSummaryResponse summary(String bankId, UUID userUuid) {
        FinanceAccountRow account = ledgerTransactionService.findAccount(bankId, userUuid, USER_ACCOUNT_TYPE)
                .orElseGet(() -> ledgerTransactionService.createAccount(bankId, userUuid, USER_ACCOUNT_TYPE, 0, false));

        return new FinanceAccountSummaryResponse(
                bankId,
                account.id(),
                userUuid,
                ledgerTransactionService.balanceOf(account.id()),
                hasResidentialWelcomePackage(bankId, userUuid),
                residentialWelcomePackageUnits
        );
    }

    public AdminCentralBankGrantResponse grantCentralBankMoneyToUser(
            String bankId,
            UUID userUuid,
            long amountUnits,
            UUID createdByUserUuid
    ) {
        if (bankId == null || bankId.isBlank()) {
            throw new IllegalArgumentException("bankId is required");
        }
        if (userUuid == null) {
            throw new IllegalArgumentException("userUuid is required");
        }
        if (amountUnits <= 0) {
            throw new IllegalArgumentException("amountUnits must be greater than zero");
        }

        return transactionTemplate.execute(status -> {
            FinanceAccountRow userAccount = ensureUserAccount(bankId, userUuid);
            FinanceAccountRow centralBankAccount = ensureCentralBankAccount(bankId);
            String grantId = UUID.randomUUID().toString();

            mintCentralBankShortfall(
                    bankId,
                    centralBankAccount,
                    amountUnits,
                    createdByUserUuid,
                    "admin-central-bank-grant-mint:" + grantId,
                    ADMIN_CENTRAL_BANK_GRANT_MINT_REASON
            );

            LedgerTransactionResult grantTransaction = ledgerTransactionService.executeLedgerTransaction(
                    bankId,
                    ADMIN_CENTRAL_BANK_GRANT_TYPE,
                    ADMIN_CENTRAL_BANK_GRANT_REASON,
                    createdByUserUuid,
                    List.of(
                            new LedgerLeg(centralBankAccount.id(), LedgerDirection.DEBIT, amountUnits),
                            new LedgerLeg(userAccount.id(), LedgerDirection.CREDIT, amountUnits)
                    )
            );
            physicalCoinService.transferActiveCoins(
                    centralBankOwnerUuid,
                    userUuid,
                    grantTransaction.transactionId(),
                    amountUnits
            );

            return new AdminCentralBankGrantResponse(
                    grantTransaction.transactionId(),
                    centralBankAccount.id(),
                    ledgerTransactionService.balanceOf(centralBankAccount.id()),
                    userAccount.id(),
                    ledgerTransactionService.balanceOf(userAccount.id()),
                    userUuid,
                    amountUnits
            );
        });
    }

    public FinanceAccountSummaryResponse reclaimResidentialWelcomePackageForAccountDeletion(
            String bankId,
            UUID userUuid,
            UUID createdByUserUuid
    ) {
        if (bankId == null || bankId.isBlank()) {
            throw new IllegalArgumentException("bankId is required");
        }
        if (userUuid == null) {
            throw new IllegalArgumentException("userUuid is required");
        }

        return transactionTemplate.execute(status -> {
            FinanceAccountRow userAccount = ensureUserAccount(bankId, userUuid);
            FinanceAccountRow centralBankAccount = ensureCentralBankAccount(bankId);

            if (!hasResidentialWelcomePackage(bankId, userUuid)
                    || hasResidentialWelcomePackageReclaim(bankId, userUuid)) {
                return summary(bankId, userUuid);
            }

            long balance = ledgerTransactionService.balanceOf(userAccount.id());
            if (balance < residentialWelcomePackageUnits) {
                throw new IllegalArgumentException(
                        "Cannot delete account while residential welcome package funds have already been spent"
                );
            }

            LedgerTransactionResult reclaimTransaction = ledgerTransactionService.executeLedgerTransaction(
                    bankId,
                    RESIDENTIAL_WELCOME_PACKAGE_RECLAIM_TYPE,
                    RESIDENTIAL_WELCOME_PACKAGE_RECLAIM_REASON,
                    createdByUserUuid,
                    residentialWelcomePackageReclaimKey(userUuid),
                    List.of(
                            new LedgerLeg(userAccount.id(), LedgerDirection.DEBIT, residentialWelcomePackageUnits),
                            new LedgerLeg(centralBankAccount.id(), LedgerDirection.CREDIT, residentialWelcomePackageUnits)
                    )
            );
            physicalCoinService.transferActiveCoins(
                    userUuid,
                    centralBankOwnerUuid,
                    reclaimTransaction.transactionId(),
                    residentialWelcomePackageUnits
            );

            return summary(bankId, userUuid);
        });
    }

    private FinanceAccountRow ensureUserAccount(String bankId, UUID userUuid) {
        return ledgerTransactionService.findAccount(bankId, userUuid, USER_ACCOUNT_TYPE)
                .orElseGet(() -> ledgerTransactionService.createAccount(bankId, userUuid, USER_ACCOUNT_TYPE, 0, false));
    }

    private FinanceAccountRow ensureCentralBankAccount(String bankId) {
        return ledgerTransactionService.findAccountWithoutOwner(bankId, CENTRAL_BANK_ACCOUNT_TYPE)
                .orElseGet(() -> ledgerTransactionService.createAccountWithoutOwner(bankId, CENTRAL_BANK_ACCOUNT_TYPE, 0, false));
    }

    private void mintCentralBankShortfall(
            String bankId,
            FinanceAccountRow centralBankAccount,
            long requiredUnits,
            UUID createdByUserUuid,
            String idempotencyKey,
            String reason
    ) {
        long balance = ledgerTransactionService.balanceOf(centralBankAccount.id());
        long activeCoins = physicalCoinService.countActiveCoins(centralBankOwnerUuid);
        long missingBalance = Math.max(0, requiredUnits - balance);
        long missingCoins = Math.max(0, requiredUnits - activeCoins);
        long missingUnits = Math.max(missingBalance, missingCoins);
        if (missingUnits == 0) {
            return;
        }

        LedgerTransactionResult mintTransaction = ledgerTransactionService.executeMintTransaction(
                bankId,
                CENTRAL_BANK_MINT_TYPE,
                reason,
                createdByUserUuid,
                idempotencyKey,
                List.of(new LedgerLeg(centralBankAccount.id(), LedgerDirection.CREDIT, missingUnits))
        );
        physicalCoinService.mintCoins(centralBankOwnerUuid, mintTransaction.transactionId(), missingUnits);
    }

    private void backfillPhysicalWelcomePackageCoins(String bankId, UUID userUuid) {
        long userCoins = physicalCoinService.countActiveCoins(userUuid);
        if (userCoins >= residentialWelcomePackageUnits) {
            return;
        }

        UUID mintTransactionId = completedTransactionId(
                bankId,
                CENTRAL_BANK_MINT_TYPE,
                residentialWelcomePackageMintKey(userUuid)
        );
        UUID welcomePackageTransactionId = completedTransactionId(
                bankId,
                RESIDENTIAL_WELCOME_PACKAGE_TYPE,
                residentialWelcomePackageKey(userUuid)
        );

        long missingCoins = residentialWelcomePackageUnits - userCoins;
        long centralBankCoins = physicalCoinService.countActiveCoins(centralBankOwnerUuid);
        if (centralBankCoins < missingCoins) {
            physicalCoinService.mintCoins(centralBankOwnerUuid, mintTransactionId, missingCoins - centralBankCoins);
        }
        physicalCoinService.transferActiveCoins(
                centralBankOwnerUuid,
                userUuid,
                welcomePackageTransactionId,
                missingCoins
        );
    }

    private boolean hasResidentialWelcomePackage(String bankId, UUID userUuid) {
        return hasCompletedTransaction(bankId, RESIDENTIAL_WELCOME_PACKAGE_TYPE, residentialWelcomePackageKey(userUuid));
    }

    private boolean hasResidentialWelcomePackageReclaim(String bankId, UUID userUuid) {
        return hasCompletedTransaction(
                bankId,
                RESIDENTIAL_WELCOME_PACKAGE_RECLAIM_TYPE,
                residentialWelcomePackageReclaimKey(userUuid)
        );
    }

    private boolean hasCompletedTransaction(String bankId, String transactionType, String idempotencyKey) {
        Boolean exists = jdbcTemplate.queryForObject("""
                select exists (
                    select 1
                    from finance.ledger_transactions
                    where bank_id = ?
                      and transaction_type = ?
                      and idempotency_key = ?
                      and status = 'completed'
                )
                """, Boolean.class, bankId, transactionType, idempotencyKey);

        return Boolean.TRUE.equals(exists);
    }

    private UUID completedTransactionId(String bankId, String transactionType, String idempotencyKey) {
        return jdbcTemplate.queryForObject("""
                select id
                from finance.ledger_transactions
                where bank_id = ?
                  and transaction_type = ?
                  and idempotency_key = ?
                  and status = 'completed'
                order by created_at
                limit 1
                """, UUID.class, bankId, transactionType, idempotencyKey);
    }

    private String residentialWelcomePackageKey(UUID userUuid) {
        return "residential-welcome-package:" + userUuid;
    }

    private String residentialWelcomePackageMintKey(UUID userUuid) {
        return "residential-welcome-package-mint:" + userUuid;
    }

    private String residentialWelcomePackageReclaimKey(UUID userUuid) {
        return "residential-welcome-package-reclaim:" + userUuid;
    }
}
