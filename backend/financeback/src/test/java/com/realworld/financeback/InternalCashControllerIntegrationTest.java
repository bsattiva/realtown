package com.realworld.financeback;

import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
class InternalCashControllerIntegrationTest {
    private static final String INTERNAL_TOKEN = "dev-finance-token";

    private final String bankId = "test-cash-bank-" + UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @AfterEach
    void cleanUp() {
        jdbcTemplate.update("""
                delete from finance.coin_ownership_events e
                using finance.ledger_transactions t
                where e.transaction_id = t.id
                  and t.bank_id = ?
                """, bankId);
        jdbcTemplate.update("""
                delete from finance.cash_coins cc
                using finance.cash_notes cn
                where cc.cash_note_id = cn.id
                  and cn.bank_id = ?
                """, bankId);
        jdbcTemplate.update("""
                delete from finance.cash_notes c
                using finance.accounts a
                where c.account_id = a.id
                  and a.bank_id = ?
                """, bankId);
        jdbcTemplate.update("""
                delete from finance.ledger_entries e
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
        jdbcTemplate.update("delete from finance.ledger_transactions where bank_id = ?", bankId);
        jdbcTemplate.update("delete from finance.accounts where bank_id = ?", bankId);
    }

    @Test
    void createsBearerCashFromPhysicalUserCoins() throws Exception {
        UUID buyerUuid = UUID.randomUUID();
        grantWelcomePackage(buyerUuid);

        String response = mockMvc.perform(post("/internal/cash")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCashJson(buyerUuid, 30)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountUnits", is(30)))
                .andExpect(jsonPath("$.remainingUnits", is(30)))
                .andExpect(jsonPath("$.ownerBalanceUnits", is(70)))
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode json = objectMapper.readTree(response);
        UUID cashNoteId = UUID.fromString(json.get("cashNoteId").asText());
        assertNotNull(json.get("cashCode").asText());
        assertCashBarcode(json.get("cashCodeBarcodePng").asText());
        assertEquals(70, userBalance(buyerUuid));
        assertEquals(70, activeCoinCount(buyerUuid));
        assertEquals(30, activeCashCoinCount(cashNoteId));
        assertEquals(30, cashNoteRemaining(cashNoteId));
        assertEquals(0, rawCashCodeCount());
    }

    @Test
    void claimsCashAndIssuesBearerChange() throws Exception {
        UUID buyerUuid = UUID.randomUUID();
        UUID sellerUuid = UUID.randomUUID();
        grantWelcomePackage(buyerUuid);

        JsonNode cash = objectMapper.readTree(mockMvc.perform(post("/internal/cash")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCashJson(buyerUuid, 30)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());

        UUID cashNoteId = UUID.fromString(cash.get("cashNoteId").asText());
        String cashCode = cash.get("cashCode").asText();

        JsonNode claim = objectMapper.readTree(mockMvc.perform(post("/internal/cash/claim")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(claimCashJson(cashCode, sellerUuid, 25)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.claimedUnits", is(25)))
                .andExpect(jsonPath("$.sellerBalanceUnits", is(25)))
                .andExpect(jsonPath("$.changeUnits", is(5)))
                .andReturn()
                .getResponse()
                .getContentAsString());

        UUID changeNoteId = UUID.fromString(claim.get("changeCashNoteId").asText());
        assertNotNull(claim.get("changeCashCode").asText());
        assertCashBarcode(claim.get("changeCashCodeBarcodePng").asText());
        assertEquals(70, userBalance(buyerUuid));
        assertEquals(25, userBalance(sellerUuid));
        assertEquals(70, activeCoinCount(buyerUuid));
        assertEquals(25, activeCoinCount(sellerUuid));
        assertEquals(0, activeCashCoinCount(cashNoteId));
        assertEquals(5, activeCashCoinCount(changeNoteId));
        assertEquals("spent", cashNoteStatus(cashNoteId));
        assertEquals(5, cashNoteRemaining(changeNoteId));
        assertEquals(1, cashNoteCount("active"));
        assertEquals(1, cashNoteCount("spent"));
    }

    @Test
    void rejectsClaimAboveRemainingCash() throws Exception {
        UUID buyerUuid = UUID.randomUUID();
        UUID sellerUuid = UUID.randomUUID();
        grantWelcomePackage(buyerUuid);

        JsonNode cash = objectMapper.readTree(mockMvc.perform(post("/internal/cash")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCashJson(buyerUuid, 10)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());

        mockMvc.perform(post("/internal/cash/claim")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(claimCashJson(cash.get("cashCode").asText(), sellerUuid, 11)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Cash note does not contain enough coins")));
    }

    @Test
    void depositsCashBackIntoUserCoins() throws Exception {
        UUID buyerUuid = UUID.randomUUID();
        grantWelcomePackage(buyerUuid);

        JsonNode cash = objectMapper.readTree(mockMvc.perform(post("/internal/cash")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCashJson(buyerUuid, 30)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());

        UUID cashNoteId = UUID.fromString(cash.get("cashNoteId").asText());
        mockMvc.perform(post("/internal/cash/deposit")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(depositCashJson(cash.get("cashCode").asText(), buyerUuid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cashNoteId", is(cashNoteId.toString())))
                .andExpect(jsonPath("$.depositedUnits", is(30)))
                .andExpect(jsonPath("$.ownerBalanceUnits", is(100)));

        assertEquals(100, userBalance(buyerUuid));
        assertEquals(100, activeCoinCount(buyerUuid));
        assertEquals(0, activeCashCoinCount(cashNoteId));
        assertEquals("spent", cashNoteStatus(cashNoteId));
        assertEquals(0, cashNoteRemaining(cashNoteId));
    }

    @Test
    void consolidatesCashNotesIntoLargerBearerNote() throws Exception {
        UUID buyerUuid = UUID.randomUUID();
        grantWelcomePackage(buyerUuid);

        JsonNode firstCash = objectMapper.readTree(mockMvc.perform(post("/internal/cash")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCashJson(buyerUuid, 10)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        JsonNode secondCash = objectMapper.readTree(mockMvc.perform(post("/internal/cash")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCashJson(buyerUuid, 15)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());

        UUID firstCashNoteId = UUID.fromString(firstCash.get("cashNoteId").asText());
        UUID secondCashNoteId = UUID.fromString(secondCash.get("cashNoteId").asText());
        JsonNode consolidated = objectMapper.readTree(mockMvc.perform(post("/internal/cash/consolidate")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(consolidateCashJson(
                                firstCash.get("cashCode").asText(),
                                secondCash.get("cashCode").asText(),
                                25,
                                buyerUuid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountUnits", is(25)))
                .andExpect(jsonPath("$.changeUnits", is(0)))
                .andExpect(jsonPath("$.spentCashNoteIds.length()", is(2)))
                .andReturn()
                .getResponse()
                .getContentAsString());

        UUID consolidatedCashNoteId = UUID.fromString(consolidated.get("cashNoteId").asText());
        assertNotNull(consolidated.get("cashCode").asText());
        assertCashBarcode(consolidated.get("cashCodeBarcodePng").asText());
        assertEquals(75, userBalance(buyerUuid));
        assertEquals(75, activeCoinCount(buyerUuid));
        assertEquals(0, activeCashCoinCount(firstCashNoteId));
        assertEquals(0, activeCashCoinCount(secondCashNoteId));
        assertEquals(25, activeCashCoinCount(consolidatedCashNoteId));
        assertEquals("spent", cashNoteStatus(firstCashNoteId));
        assertEquals("spent", cashNoteStatus(secondCashNoteId));
        assertEquals(25, cashNoteRemaining(consolidatedCashNoteId));
        assertEquals(1, cashNoteCount("active"));
        assertEquals(2, cashNoteCount("spent"));
    }

    @Test
    void splitsBearerCashNotesWhenSelectedNotesAreTooLarge() throws Exception {
        UUID buyerUuid = UUID.randomUUID();
        grantWelcomePackage(buyerUuid);

        JsonNode ten = objectMapper.readTree(mockMvc.perform(post("/internal/cash")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCashJson(buyerUuid, 10)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        JsonNode twenty = objectMapper.readTree(mockMvc.perform(post("/internal/cash")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCashJson(buyerUuid, 20)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());

        UUID tenNoteId = UUID.fromString(ten.get("cashNoteId").asText());
        UUID twentyNoteId = UUID.fromString(twenty.get("cashNoteId").asText());
        JsonNode consolidated = objectMapper.readTree(mockMvc.perform(post("/internal/cash/consolidate")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(consolidateCashJson(
                                ten.get("cashCode").asText(),
                                twenty.get("cashCode").asText(),
                                25,
                                buyerUuid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountUnits", is(25)))
                .andExpect(jsonPath("$.changeUnits", is(5)))
                .andExpect(jsonPath("$.spentCashNoteIds.length()", is(2)))
                .andReturn()
                .getResponse()
                .getContentAsString());

        UUID consolidatedCashNoteId = UUID.fromString(consolidated.get("cashNoteId").asText());
        UUID changeCashNoteId = UUID.fromString(consolidated.get("changeCashNoteId").asText());
        assertNotNull(consolidated.get("cashCode").asText());
        assertNotNull(consolidated.get("changeCashCode").asText());
        assertCashBarcode(consolidated.get("cashCodeBarcodePng").asText());
        assertCashBarcode(consolidated.get("changeCashCodeBarcodePng").asText());
        assertEquals(70, userBalance(buyerUuid));
        assertEquals(70, activeCoinCount(buyerUuid));
        assertEquals(0, activeCashCoinCount(tenNoteId));
        assertEquals(0, activeCashCoinCount(twentyNoteId));
        assertEquals(25, activeCashCoinCount(consolidatedCashNoteId));
        assertEquals(5, activeCashCoinCount(changeCashNoteId));
        assertEquals("spent", cashNoteStatus(tenNoteId));
        assertEquals("spent", cashNoteStatus(twentyNoteId));
    }

    @Test
    void splitsSingleBearerCashNoteWhenItIsTooLarge() throws Exception {
        UUID buyerUuid = UUID.randomUUID();
        grantWelcomePackage(buyerUuid);

        JsonNode cash = objectMapper.readTree(mockMvc.perform(post("/internal/cash")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCashJson(buyerUuid, 28)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());

        UUID cashNoteId = UUID.fromString(cash.get("cashNoteId").asText());
        JsonNode consolidated = objectMapper.readTree(mockMvc.perform(post("/internal/cash/consolidate")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(singleConsolidateCashJson(cash.get("cashCode").asText(), 25, buyerUuid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amountUnits", is(25)))
                .andExpect(jsonPath("$.changeUnits", is(3)))
                .andExpect(jsonPath("$.spentCashNoteIds.length()", is(1)))
                .andReturn()
                .getResponse()
                .getContentAsString());

        UUID consolidatedCashNoteId = UUID.fromString(consolidated.get("cashNoteId").asText());
        UUID changeCashNoteId = UUID.fromString(consolidated.get("changeCashNoteId").asText());
        assertNotNull(consolidated.get("cashCode").asText());
        assertNotNull(consolidated.get("changeCashCode").asText());
        assertCashBarcode(consolidated.get("cashCodeBarcodePng").asText());
        assertCashBarcode(consolidated.get("changeCashCodeBarcodePng").asText());
        assertEquals(72, userBalance(buyerUuid));
        assertEquals(72, activeCoinCount(buyerUuid));
        assertEquals(0, activeCashCoinCount(cashNoteId));
        assertEquals(25, activeCashCoinCount(consolidatedCashNoteId));
        assertEquals(3, activeCashCoinCount(changeCashNoteId));
        assertEquals("spent", cashNoteStatus(cashNoteId));
    }

    @Test
    void rejectsBearerConsolidationWhenSuppliedNotesDoNotHaveEnoughCash() throws Exception {
        UUID buyerUuid = UUID.randomUUID();
        grantWelcomePackage(buyerUuid);

        JsonNode cash = objectMapper.readTree(mockMvc.perform(post("/internal/cash")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createCashJson(buyerUuid, 10)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());

        mockMvc.perform(post("/internal/cash/consolidate")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(singleConsolidateCashJson(cash.get("cashCode").asText(), 11, buyerUuid)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error", is("Cash notes do not contain enough coins")));
    }

    private void grantWelcomePackage(UUID userUuid) throws Exception {
        mockMvc.perform(post("/internal/benefits/residential-welcome-package")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "bankId": "%s",
                                  "userUuid": "%s",
                                  "createdByUserUuid": "%s"
                                }
                                """.formatted(bankId, userUuid, userUuid)))
                .andExpect(status().isOk());
    }

    private String createCashJson(UUID ownerUuid, long amountUnits) {
        return """
                {
                  "bankId": "%s",
                  "ownerUuid": "%s",
                  "amountUnits": %d,
                  "createdByUserUuid": "%s"
                }
                """.formatted(bankId, ownerUuid, amountUnits, ownerUuid);
    }

    private String claimCashJson(String cashCode, UUID sellerUuid, long amountUnits) {
        return """
                {
                  "bankId": "%s",
                  "cashCode": "%s",
                  "sellerOwnerUuid": "%s",
                  "amountUnits": %d,
                  "createdByUserUuid": "%s"
                }
                """.formatted(bankId, cashCode, sellerUuid, amountUnits, sellerUuid);
    }

    private String depositCashJson(String cashCode, UUID ownerUuid) {
        return """
                {
                  "bankId": "%s",
                  "cashCode": "%s",
                  "ownerUuid": "%s",
                  "createdByUserUuid": "%s"
                }
                """.formatted(bankId, cashCode, ownerUuid, ownerUuid);
    }

    private String consolidateCashJson(String firstCashCode, String secondCashCode, long amountUnits, UUID createdByUserUuid) {
        return """
                {
                  "bankId": "%s",
                  "cashCodes": ["%s", "%s"],
                  "amountUnits": %d,
                  "createdByUserUuid": "%s"
                }
                """.formatted(bankId, firstCashCode, secondCashCode, amountUnits, createdByUserUuid);
    }

    private String singleConsolidateCashJson(String cashCode, long amountUnits, UUID createdByUserUuid) {
        return """
                {
                  "bankId": "%s",
                  "cashCodes": ["%s"],
                  "amountUnits": %d,
                  "createdByUserUuid": "%s"
                }
                """.formatted(bankId, cashCode, amountUnits, createdByUserUuid);
    }

    private long userBalance(UUID ownerUuid) {
        Long balance = jdbcTemplate.queryForObject("""
                select balance_units
                from finance.accounts
                where bank_id = ?
                  and owner_uuid = ?
                  and account_type = 'user'
                """, Long.class, bankId, ownerUuid);
        return balance == null ? 0 : balance;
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

    private long activeCashCoinCount(UUID cashNoteId) {
        Long count = jdbcTemplate.queryForObject("""
                select count(*)
                from finance.cash_coins
                where cash_note_id = ?
                  and status = 'active'
                """, Long.class, cashNoteId);
        return count == null ? 0 : count;
    }

    private long cashNoteRemaining(UUID cashNoteId) {
        Long remaining = jdbcTemplate.queryForObject(
                "select remaining_units from finance.cash_notes where id = ?",
                Long.class,
                cashNoteId
        );
        return remaining == null ? 0 : remaining;
    }

    private String cashNoteStatus(UUID cashNoteId) {
        return jdbcTemplate.queryForObject(
                "select status from finance.cash_notes where id = ?",
                String.class,
                cashNoteId
        );
    }

    private int cashNoteCount(String status) {
        Integer count = jdbcTemplate.queryForObject("""
                select count(*)
                from finance.cash_notes
                where bank_id = ?
                  and status = ?
                """, Integer.class, bankId, status);
        return count == null ? 0 : count;
    }

    private int rawCashCodeCount() {
        Integer count = jdbcTemplate.queryForObject("""
                select count(*)
                from information_schema.columns
                where table_schema = 'finance'
                  and table_name = 'cash_notes'
                  and column_name = 'cash_code'
                """, Integer.class);
        return count == null ? 0 : count;
    }

    private void assertCashBarcode(String barcodePng) {
        assertThat(barcodePng, startsWith("data:image/png;base64,"));
    }
}
