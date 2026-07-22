package com.realworld.financeback;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class InternalBenefitsControllerIntegrationTest {
    private static final String INTERNAL_TOKEN = "dev-finance-token";
    private static final UUID CENTRAL_BANK_OWNER_UUID = UUID.fromString("00000000-0000-0000-0000-000000000000");

    private final String bankId = "test-benefit-bank-" + UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("""
                delete from finance.coin_ownership_events e
                using finance.ledger_transactions t
                where e.transaction_id = t.id
                  and t.bank_id = ?
                """, bankId);
        jdbcTemplate.update("""
                delete from finance.coins c
                using finance.ledger_transactions t
                where c.created_from_transaction_id = t.id
                  and t.bank_id = ?
                """, bankId);
        jdbcTemplate.update("""
                delete from tile_coin_sectors s
                where not exists (
                    select 1 from finance.coins c where c.sector_id = s.id
                )
                  and not exists (
                    select 1 from finance.cash_coins cc where cc.sector_id = s.id
                )
                """);
        jdbcTemplate.update("""
                update world_tiles wt
                set financed = false,
                    updated_at = now()
                where financed = true
                  and not exists (
                    select 1 from tile_coin_sectors s where s.tile_uuid = wt.uuid
                )
                """);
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
    void grantsResidentialWelcomePackageOnce() throws Exception {
        UUID userUuid = UUID.randomUUID();

        mockMvc.perform(post("/internal/benefits/residential-welcome-package")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(packageJson(userUuid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bankId", is(bankId)))
                .andExpect(jsonPath("$.ownerUuid", is(userUuid.toString())))
                .andExpect(jsonPath("$.balanceUnits", is(100)))
                .andExpect(jsonPath("$.residentialWelcomePackageGranted", is(true)))
                .andExpect(jsonPath("$.residentialWelcomePackageUnits", is(100)));

        assertEquals(100, userBalance(userUuid));
        assertEquals(0, centralBankBalance());
        assertEquals(100, activeCoinCount(userUuid));
        assertEquals(0, activeCoinCount(CENTRAL_BANK_OWNER_UUID));
        assertEquals(100, coinSectorCount());
        assertEquals(200, coinOwnershipEventCount());
        assertEquals(1, transactionCount("central_bank_mint"));
        assertEquals(1, transactionCount("residential_welcome_package"));
    }

    @Test
    void repeatedGrantDoesNotDoublePay() throws Exception {
        UUID userUuid = UUID.randomUUID();

        for (int i = 0; i < 2; i += 1) {
            mockMvc.perform(post("/internal/benefits/residential-welcome-package")
                            .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(packageJson(userUuid)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.balanceUnits", is(100)))
                    .andExpect(jsonPath("$.residentialWelcomePackageGranted", is(true)));
        }

        assertEquals(100, userBalance(userUuid));
        assertEquals(0, centralBankBalance());
        assertEquals(100, activeCoinCount(userUuid));
        assertEquals(0, activeCoinCount(CENTRAL_BANK_OWNER_UUID));
        assertEquals(100, coinSectorCount());
        assertEquals(200, coinOwnershipEventCount());
        assertEquals(1, transactionCount("central_bank_mint"));
        assertEquals(1, transactionCount("residential_welcome_package"));
    }

    @Test
    void repeatedGrantBackfillsPhysicalCoinsForLegacyLedgerOnlyPackage() throws Exception {
        UUID userUuid = UUID.randomUUID();

        mockMvc.perform(post("/internal/benefits/residential-welcome-package")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(packageJson(userUuid)))
                .andExpect(status().isOk());

        jdbcTemplate.update("""
                delete from finance.coin_ownership_events e
                using finance.ledger_transactions t
                where e.transaction_id = t.id
                  and t.bank_id = ?
                """, bankId);
        jdbcTemplate.update("""
                delete from finance.coins
                where owner_uuid in (?, ?)
                """, userUuid, CENTRAL_BANK_OWNER_UUID);
        jdbcTemplate.update("""
                delete from tile_coin_sectors s
                where not exists (
                    select 1 from finance.coins c where c.sector_id = s.id
                )
                  and not exists (
                    select 1 from finance.cash_coins cc where cc.sector_id = s.id
                )
                """);
        jdbcTemplate.update("update world_tiles set financed = false where financed = true");

        mockMvc.perform(post("/internal/benefits/residential-welcome-package")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(packageJson(userUuid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceUnits", is(100)))
                .andExpect(jsonPath("$.residentialWelcomePackageGranted", is(true)));

        assertEquals(100, userBalance(userUuid));
        assertEquals(0, centralBankBalance());
        assertEquals(100, activeCoinCount(userUuid));
        assertEquals(0, activeCoinCount(CENTRAL_BANK_OWNER_UUID));
        assertEquals(100, coinSectorCount());
        assertEquals(200, coinOwnershipEventCount());
        assertEquals(1, transactionCount("central_bank_mint"));
        assertEquals(1, transactionCount("residential_welcome_package"));
    }

    @Test
    void accountDeletionReclaimsResidentialWelcomePackage() throws Exception {
        UUID userUuid = UUID.randomUUID();

        mockMvc.perform(post("/internal/benefits/residential-welcome-package")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(packageJson(userUuid)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/internal/benefits/residential-welcome-package/reclaim-for-account-deletion")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(packageJson(userUuid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceUnits", is(0)))
                .andExpect(jsonPath("$.residentialWelcomePackageGranted", is(true)));

        assertEquals(0, userBalance(userUuid));
        assertEquals(100, centralBankBalance());
        assertEquals(0, activeCoinCount(userUuid));
        assertEquals(100, activeCoinCount(CENTRAL_BANK_OWNER_UUID));
        assertEquals(100, coinSectorCount());
        assertEquals(300, coinOwnershipEventCount());
        assertEquals(1, transactionCount("central_bank_mint"));
        assertEquals(1, transactionCount("residential_welcome_package"));
        assertEquals(1, transactionCount("residential_welcome_package_reclaim"));
    }

    @Test
    void accountDeletionReclaimIsIdempotent() throws Exception {
        UUID userUuid = UUID.randomUUID();

        mockMvc.perform(post("/internal/benefits/residential-welcome-package")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(packageJson(userUuid)))
                .andExpect(status().isOk());

        for (int i = 0; i < 2; i += 1) {
            mockMvc.perform(post("/internal/benefits/residential-welcome-package/reclaim-for-account-deletion")
                            .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(packageJson(userUuid)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.balanceUnits", is(0)));
        }

        assertEquals(0, userBalance(userUuid));
        assertEquals(100, centralBankBalance());
        assertEquals(0, activeCoinCount(userUuid));
        assertEquals(100, activeCoinCount(CENTRAL_BANK_OWNER_UUID));
        assertEquals(100, coinSectorCount());
        assertEquals(300, coinOwnershipEventCount());
        assertEquals(1, transactionCount("central_bank_mint"));
        assertEquals(1, transactionCount("residential_welcome_package_reclaim"));
    }

    @Test
    void accountDeletionReclaimBlocksWhenWelcomePackageWasSpent() throws Exception {
        UUID userUuid = UUID.randomUUID();
        UUID sellerUuid = UUID.randomUUID();

        mockMvc.perform(post("/internal/benefits/residential-welcome-package")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(packageJson(userUuid)))
                .andExpect(status().isOk());
        createUserAccount(sellerUuid);
        transfer(userUuid, sellerUuid, 1);

        mockMvc.perform(post("/internal/benefits/residential-welcome-package/reclaim-for-account-deletion")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(packageJson(userUuid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Cannot delete account while residential welcome package funds have already been spent")));

        assertEquals(99, userBalance(userUuid));
        assertEquals(0, centralBankBalance());
        assertEquals(100, activeCoinCount(userUuid));
        assertEquals(0, activeCoinCount(CENTRAL_BANK_OWNER_UUID));
        assertEquals(1, transactionCount("central_bank_mint"));
        assertEquals(0, transactionCount("residential_welcome_package_reclaim"));
    }

    @Test
    void accountSummaryCreatesEmptyAccountBeforeGrant() throws Exception {
        UUID userUuid = UUID.randomUUID();

        mockMvc.perform(get("/internal/accounts/{bankId}/owners/{ownerUuid}/summary", bankId, userUuid)
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceUnits", is(0)))
                .andExpect(jsonPath("$.residentialWelcomePackageGranted", is(false)));
    }

    @Test
    void rejectsMissingToken() throws Exception {
        mockMvc.perform(post("/internal/benefits/residential-welcome-package")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(packageJson(UUID.randomUUID())))
                .andExpect(status().isUnauthorized());
    }

    private String packageJson(UUID userUuid) {
        return """
                {
                  "bankId": "%s",
                  "userUuid": "%s",
                  "createdByUserUuid": "%s"
                }
                """.formatted(bankId, userUuid, UUID.randomUUID());
    }

    private long userBalance(UUID userUuid) {
        Long balance = jdbcTemplate.queryForObject("""
                select balance_units
                from finance.accounts
                where bank_id = ?
                  and owner_uuid = ?
                  and account_type = 'user'
                """, Long.class, bankId, userUuid);
        return balance == null ? 0 : balance;
    }

    private long centralBankBalance() {
        Long balance = jdbcTemplate.queryForObject("""
                select balance_units
                from finance.accounts
                where bank_id = ?
                  and owner_uuid is null
                  and account_type = 'central_bank'
                """, Long.class, bankId);
        return balance == null ? 0 : balance;
    }

    private int transactionCount(String transactionType) {
        Integer count = jdbcTemplate.queryForObject("""
                select count(*)
                from finance.ledger_transactions
                where bank_id = ?
                  and transaction_type = ?
                """, Integer.class, bankId, transactionType);
        return count == null ? 0 : count;
    }

    private long activeCoinCount(UUID ownerUuid) {
        Long count = jdbcTemplate.queryForObject("""
                select count(*)
                from finance.coins
                where owner_uuid = ?
                  and status = 'active'
                """, Long.class, ownerUuid);
        return count == null ? 0 : count;
    }

    private long coinSectorCount() {
        Long count = jdbcTemplate.queryForObject("""
                select count(*)
                from tile_coin_sectors s
                join finance.coins c on c.sector_id = s.id
                join finance.ledger_transactions t on t.id = c.created_from_transaction_id
                where t.bank_id = ?
                """, Long.class, bankId);
        return count == null ? 0 : count;
    }

    private long coinOwnershipEventCount() {
        Long count = jdbcTemplate.queryForObject("""
                select count(*)
                from finance.coin_ownership_events e
                join finance.ledger_transactions t on t.id = e.transaction_id
                where t.bank_id = ?
                """, Long.class, bankId);
        return count == null ? 0 : count;
    }

    private void createUserAccount(UUID userUuid) {
        jdbcTemplate.update("""
                insert into finance.accounts (
                    bank_id, owner_uuid, account_type, balance_units, allow_negative_balance
                )
                values (?, ?, 'user', 0, false)
                """, bankId, userUuid);
    }

    private void transfer(UUID buyerUuid, UUID sellerUuid, long amountUnits) {
        UUID buyerAccountId = accountId(buyerUuid);
        UUID sellerAccountId = accountId(sellerUuid);
        UUID transactionId = jdbcTemplate.queryForObject("""
                insert into finance.ledger_transactions (
                    bank_id, transaction_type, status, reason, completed_at
                )
                values (?, 'sale', 'completed', 'test sale', now())
                returning id
                """, UUID.class, bankId);

        jdbcTemplate.update("""
                insert into finance.ledger_entries (transaction_id, account_id, direction, amount_units)
                values (?, ?, 'debit', ?), (?, ?, 'credit', ?)
                """, transactionId, buyerAccountId, amountUnits, transactionId, sellerAccountId, amountUnits);
        jdbcTemplate.update("update finance.accounts set balance_units = balance_units - ? where id = ?", amountUnits, buyerAccountId);
        jdbcTemplate.update("update finance.accounts set balance_units = balance_units + ? where id = ?", amountUnits, sellerAccountId);
    }

    private UUID accountId(UUID userUuid) {
        return jdbcTemplate.queryForObject("""
                select id
                from finance.accounts
                where bank_id = ?
                  and owner_uuid = ?
                  and account_type = 'user'
                """, UUID.class, bankId, userUuid);
    }
}
