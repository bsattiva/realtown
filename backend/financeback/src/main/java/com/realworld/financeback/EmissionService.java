package com.realworld.financeback;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class EmissionService {
    private static final Logger log = LoggerFactory.getLogger(EmissionService.class);

    private final JdbcTemplate jdbcTemplate;
    private final TokenHasher tokenHasher;
    private final FinanceMailService mailService;
    private final PhysicalCoinService physicalCoinService;
    private final TransactionTemplate transactionTemplate;
    private final Duration emissionDelay;
    private final UUID centralBankOwnerUuid;

    public EmissionService(
            JdbcTemplate jdbcTemplate,
            TokenHasher tokenHasher,
            FinanceMailService mailService,
            PhysicalCoinService physicalCoinService,
            PlatformTransactionManager transactionManager,
            @Value("${finance.emission-delay}") Duration emissionDelay,
            @Value("${finance.central-bank-owner-uuid}") UUID centralBankOwnerUuid
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.tokenHasher = tokenHasher;
        this.mailService = mailService;
        this.physicalCoinService = physicalCoinService;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.emissionDelay = emissionDelay;
        this.centralBankOwnerUuid = centralBankOwnerUuid;
    }

    public EmissionRequestCreateResponse createRequest(EmissionRequestCreateRequest request) {
        String token = tokenHasher.newToken();
        String tokenHash = tokenHasher.hash(token);
        OffsetDateTime executeAfter = OffsetDateTime.now().plus(emissionDelay);

        EmissionRequestRow row = transactionTemplate.execute(status -> jdbcTemplate.queryForObject("""
                insert into finance.emission_requests (
                    amount, requested_by_user_id, requested_by_user_uuid,
                    requested_by_email, cancel_token_hash, execute_after
                )
                values (?, ?, ?, ?, ?, ?)
                returning id, amount, status, requested_by_user_id, requested_by_user_uuid,
                          requested_by_email, execute_after
                """, emissionRequestRowMapper(),
                request.amount(),
                request.requestedByUserId(),
                request.requestedByUserUuid(),
                request.requestedByEmail(),
                tokenHash,
                executeAfter
        ));

        String cancelUrl = buildCancelUrl(request.cancelBaseUrl(), row.id(), token);

        try {
            mailService.sendEmissionRequested(row.requestedByEmail(), row.id(), row.amount(), row.executeAfter(), cancelUrl);
        } catch (Exception e) {
            markFailed(row.id(), "Unable to send cancellation email: " + e.getMessage());
            throw e;
        }

        return new EmissionRequestCreateResponse(row.id(), row.amount(), row.status(), row.executeAfter(), cancelUrl);
    }

    public EmissionCancelResponse cancelRequest(UUID requestId, String token) {
        String tokenHash = tokenHasher.hash(token);
        EmissionRequestRow row = transactionTemplate.execute(status -> {
            EmissionRequestRow locked = findRequestForUpdate(requestId);
            if (!"pending".equals(locked.status())) {
                throw new IllegalStateException("Emission request is not pending");
            }

            int updated = jdbcTemplate.update("""
                    update finance.emission_requests
                    set status = 'cancelled',
                        cancelled_at = now()
                    where id = ?
                      and status = 'pending'
                      and cancel_token_hash = ?
                      and execute_after > now()
                    """, requestId, tokenHash);

            if (updated != 1) {
                throw new IllegalArgumentException("Invalid or expired cancellation token");
            }

            return findRequest(requestId);
        });

        mailService.sendEmissionCancelled(row.requestedByEmail(), row.id(), row.amount());
        return new EmissionCancelResponse(row.id(), row.status(), OffsetDateTime.now());
    }

    @Scheduled(fixedDelayString = "${finance.executor-fixed-delay-ms}")
    public void executeDueRequests() {
        List<UUID> dueRequestIds = jdbcTemplate.queryForList("""
                select id
                from finance.emission_requests
                where status = 'pending'
                  and execute_after <= now()
                order by execute_after, requested_at
                limit 10
                """, UUID.class);

        for (UUID requestId : dueRequestIds) {
            try {
                executeDueRequest(requestId);
            } catch (Exception e) {
                log.error("Unable to execute emission request {}", requestId, e);
            }
        }
    }

    public void executeDueRequest(UUID requestId) {
        EmissionRequestRow row = findRequest(requestId);
        try {
            EmissionExecutionResult result = transactionTemplate.execute(status -> {
                EmissionRequestRow locked = findRequestForUpdate(requestId);
                if (!"pending".equals(locked.status()) || locked.executeAfter().isAfter(OffsetDateTime.now())) {
                    return null;
                }

                jdbcTemplate.update("""
                        update finance.emission_requests
                        set status = 'executing'
                        where id = ?
                        """, requestId);

                EmissionExecutionResult executionResult = emitCoins(locked.id(), locked.amount());
                jdbcTemplate.update("""
                        update finance.emission_requests
                        set status = 'executed',
                            executed_at = now(),
                            result = ?::jsonb
                        where id = ?
                        """, resultJson(executionResult), requestId);

                return executionResult;
            });

            if (result != null) {
                mailService.sendEmissionExecuted(row.requestedByEmail(), row.id(), row.amount(), result.emittedCoins(), result.unlockedTiles());
            }
        } catch (Exception e) {
            markFailed(requestId, e.getMessage());
            mailService.sendEmissionFailed(row.requestedByEmail(), row.id(), row.amount(), e.getMessage());
            throw e;
        }
    }

    private EmissionExecutionResult emitCoins(UUID requestId, long amount) {
        return physicalCoinService.mintCoins(centralBankOwnerUuid, null, amount);
    }

    private EmissionRequestRow findRequest(UUID requestId) {
        return jdbcTemplate.queryForObject("""
                select id, amount, status, requested_by_user_id, requested_by_user_uuid,
                       requested_by_email, execute_after
                from finance.emission_requests
                where id = ?
                """, emissionRequestRowMapper(), requestId);
    }

    private EmissionRequestRow findRequestForUpdate(UUID requestId) {
        return jdbcTemplate.queryForObject("""
                select id, amount, status, requested_by_user_id, requested_by_user_uuid,
                       requested_by_email, execute_after
                from finance.emission_requests
                where id = ?
                for update
                """, emissionRequestRowMapper(), requestId);
    }

    private void markFailed(UUID requestId, String reason) {
        jdbcTemplate.update("""
                update finance.emission_requests
                set status = 'failed',
                    failed_at = now(),
                    failure_reason = ?
                where id = ?
                  and status in ('pending', 'executing')
                """, reason, requestId);
    }

    private String buildCancelUrl(String cancelBaseUrl, UUID requestId, String token) {
        String separator = cancelBaseUrl.contains("?") ? "&" : "?";
        return cancelBaseUrl
                + separator
                + "requestId="
                + URLEncoder.encode(requestId.toString(), StandardCharsets.UTF_8)
                + "&token="
                + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    private String resultJson(EmissionExecutionResult result) {
        return """
                {"emittedCoins":%d,"unlockedTiles":%d}
                """.formatted(result.emittedCoins(), result.unlockedTiles());
    }

    private RowMapper<EmissionRequestRow> emissionRequestRowMapper() {
        return (rs, rowNum) -> new EmissionRequestRow(
                rs.getObject("id", UUID.class),
                rs.getLong("amount"),
                rs.getString("status"),
                rs.getLong("requested_by_user_id"),
                rs.getObject("requested_by_user_uuid", UUID.class),
                rs.getString("requested_by_email"),
                rs.getObject("execute_after", OffsetDateTime.class)
        );
    }

}
