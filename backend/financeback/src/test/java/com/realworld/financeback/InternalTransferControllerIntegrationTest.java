package com.realworld.financeback;

import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Types;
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
class InternalTransferControllerIntegrationTest {
    private static final String INTERNAL_TOKEN = "dev-finance-token";

    private final String bankId = "test-transfer-bank-" + UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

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
    void rejectsMissingInternalToken() throws Exception {
        UUID fromAccount = createAccount(100, false);
        UUID toAccount = createAccount(0, false);

        mockMvc.perform(post("/internal/transfers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferJson(fromAccount, toAccount, 25)))
                .andExpect(status().isUnauthorized());

        assertEquals(100, balanceOf(fromAccount));
        assertEquals(0, balanceOf(toAccount));
        assertEquals(0, transactionCount());
    }

    @Test
    void createsSimpleTransfer() throws Exception {
        UUID fromAccount = createAccount(100, false);
        UUID toAccount = createAccount(0, false);

        mockMvc.perform(post("/internal/transfers")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferJson(fromAccount, toAccount, 25)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fromAccountId", is(fromAccount.toString())))
                .andExpect(jsonPath("$.fromBalanceUnits", is(75)))
                .andExpect(jsonPath("$.toAccountId", is(toAccount.toString())))
                .andExpect(jsonPath("$.toBalanceUnits", is(25)));

        assertEquals(75, balanceOf(fromAccount));
        assertEquals(25, balanceOf(toAccount));
        assertEquals(1, transactionCount());
        assertEquals(2, entryCount());
    }

    @Test
    void insufficientFundsReturnsBadRequestAndRollsBack() throws Exception {
        UUID fromAccount = createAccount(10, false);
        UUID toAccount = createAccount(0, false);

        mockMvc.perform(post("/internal/transfers")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferJson(fromAccount, toAccount, 25)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());

        assertEquals(10, balanceOf(fromAccount));
        assertEquals(0, balanceOf(toAccount));
        assertEquals(0, transactionCount());
        assertEquals(0, entryCount());
    }

    @Test
    void validatesPositiveAmount() throws Exception {
        UUID fromAccount = createAccount(100, false);
        UUID toAccount = createAccount(0, false);

        mockMvc.perform(post("/internal/transfers")
                        .header(InternalTokenGuard.HEADER, INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(transferJson(fromAccount, toAccount, 0)))
                .andExpect(status().isBadRequest());

        assertEquals(100, balanceOf(fromAccount));
        assertEquals(0, balanceOf(toAccount));
        assertEquals(0, transactionCount());
    }

    private String transferJson(UUID fromAccount, UUID toAccount, long amountUnits) {
        return """
                {
                  "bankId": "%s",
                  "fromAccountId": "%s",
                  "toAccountId": "%s",
                  "amountUnits": %d,
                  "reason": "test transfer",
                  "createdByUserUuid": "%s"
                }
                """.formatted(bankId, fromAccount, toAccount, amountUnits, UUID.randomUUID());
    }

    private UUID createAccount(long balanceUnits, boolean allowNegativeBalance) {
        return jdbcTemplate.queryForObject("""
                insert into finance.accounts (
                    bank_id, owner_uuid, account_type, balance_units, allow_negative_balance
                )
                values (?, ?, 'user', ?, ?)
                returning id
                """,
                new Object[]{bankId, UUID.randomUUID(), balanceUnits, allowNegativeBalance},
                new int[]{Types.VARCHAR, Types.OTHER, Types.BIGINT, Types.BOOLEAN},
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

    private int transactionCount() {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from finance.ledger_transactions where bank_id = ?",
                Integer.class,
                bankId
        );
        return count == null ? 0 : count;
    }

    private int entryCount() {
        Integer count = jdbcTemplate.queryForObject("""
                select count(*)
                from finance.ledger_entries e
                join finance.ledger_transactions t on t.id = e.transaction_id
                where t.bank_id = ?
                """, Integer.class, bankId);
        return count == null ? 0 : count;
    }
}
