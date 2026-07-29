package com.brickback.controllers;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class FinanceClient {
    private static final String INTERNAL_TOKEN_HEADER = "X-Internal-Finance-Token";

    private final RestClient restClient;
    private final String internalToken;

    public FinanceClient(
            RestClient.Builder restClientBuilder,
            @Value("${finance.internal-base-url}") String financeBaseUrl,
            @Value("${finance.internal-token}") String internalToken
    ) {
        this.restClient = restClientBuilder.baseUrl(financeBaseUrl).build();
        this.internalToken = internalToken;
    }

    public EmissionRequestCreateResponse createEmissionRequest(EmissionRequestCreateRequest request) {
        return restClient.post()
                .uri("/internal/emission-requests")
                .header(INTERNAL_TOKEN_HEADER, internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(EmissionRequestCreateResponse.class);
    }

    public EmissionCancelResponse cancelEmissionRequest(UUID requestId, String token) {
        return restClient.post()
                .uri("/internal/emission-requests/{requestId}/cancel", requestId)
                .header(INTERNAL_TOKEN_HEADER, internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EmissionCancelRequest(token))
                .retrieve()
                .body(EmissionCancelResponse.class);
    }

    public FinanceAccountSummaryResponse grantResidentialWelcomePackage(
            ResidentialWelcomePackageRequest request
    ) {
        return restClient.post()
                .uri("/internal/benefits/residential-welcome-package")
                .header(INTERNAL_TOKEN_HEADER, internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(FinanceAccountSummaryResponse.class);
    }

    public FinanceAccountSummaryResponse reclaimResidentialWelcomePackageForAccountDeletion(
            AccountDeletionReclaimRequest request
    ) {
        return restClient.post()
                .uri("/internal/benefits/residential-welcome-package/reclaim-for-account-deletion")
                .header(INTERNAL_TOKEN_HEADER, internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(FinanceAccountSummaryResponse.class);
    }

    public AdminCentralBankGrantResponse grantCentralBankMoneyToUser(AdminCentralBankGrantRequest request) {
        return restClient.post()
                .uri("/internal/benefits/admin-central-bank-grant")
                .header(INTERNAL_TOKEN_HEADER, internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(AdminCentralBankGrantResponse.class);
    }

    public FinanceAccountSummaryResponse accountSummary(String bankId, UUID ownerUuid) {
        return restClient.get()
                .uri("/internal/accounts/{bankId}/owners/{ownerUuid}/summary", bankId, ownerUuid)
                .header(INTERNAL_TOKEN_HEADER, internalToken)
                .retrieve()
                .body(FinanceAccountSummaryResponse.class);
    }

    public CashCreateResponse createCash(CashCreateRequest request) {
        return restClient.post()
                .uri("/internal/cash")
                .header(INTERNAL_TOKEN_HEADER, internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(CashCreateResponse.class);
    }

    public CashConsolidateResponse consolidateCash(CashConsolidateRequest request) {
        return restClient.post()
                .uri("/internal/cash/consolidate")
                .header(INTERNAL_TOKEN_HEADER, internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(CashConsolidateResponse.class);
    }

    public CashStatusResponse cashStatus(CashStatusRequest request) {
        return restClient.post()
                .uri("/internal/cash/status")
                .header(INTERNAL_TOKEN_HEADER, internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(CashStatusResponse.class);
    }

    public record EmissionRequestCreateRequest(
            long amount,
            long requestedByUserId,
            UUID requestedByUserUuid,
            String requestedByEmail,
            String cancelBaseUrl
    ) {
    }

    public record EmissionRequestCreateResponse(
            UUID id,
            long amount,
            String status,
            OffsetDateTime executeAfter,
            String cancelUrl
    ) {
    }

    public record EmissionCancelRequest(String token) {
    }

    public record EmissionCancelResponse(UUID id, String status, OffsetDateTime cancelledAt) {
    }

    public record ResidentialWelcomePackageRequest(
            String bankId,
            UUID userUuid,
            UUID createdByUserUuid
    ) {
    }

    public record AccountDeletionReclaimRequest(
            String bankId,
            UUID userUuid,
            UUID createdByUserUuid
    ) {
    }

    public record AdminCentralBankGrantRequest(
            String bankId,
            UUID userUuid,
            long amountUnits,
            UUID createdByUserUuid
    ) {
    }

    public record AdminCentralBankGrantResponse(
            UUID transactionId,
            UUID centralBankAccountId,
            long centralBankBalanceUnits,
            UUID userAccountId,
            long userBalanceUnits,
            UUID userUuid,
            long amountUnits
    ) {
    }

    public record FinanceAccountSummaryResponse(
            String bankId,
            UUID accountId,
            UUID ownerUuid,
            long balanceUnits,
            boolean residentialWelcomePackageGranted,
            long residentialWelcomePackageUnits
    ) {
    }

    public record CashCreateRequest(
            String bankId,
            UUID ownerUuid,
            long amountUnits,
            UUID createdByUserUuid
    ) {
    }

    public record CashCreateResponse(
            UUID cashNoteId,
            String cashCode,
            String cashCodeBarcodePng,
            long amountUnits,
            long remainingUnits,
            UUID transactionId,
            long ownerBalanceUnits
    ) {
    }

    public record CashConsolidateRequest(
            String bankId,
            java.util.List<String> cashCodes,
            long amountUnits,
            UUID createdByUserUuid
    ) {
    }

    public record CashConsolidateResponse(
            UUID transactionId,
            UUID cashNoteId,
            String cashCode,
            String cashCodeBarcodePng,
            long amountUnits,
            UUID changeCashNoteId,
            String changeCashCode,
            String changeCashCodeBarcodePng,
            long changeUnits,
            java.util.List<UUID> spentCashNoteIds
    ) {
    }

    public record CashStatusRequest(
            String bankId,
            java.util.List<String> cashCodes
    ) {
    }

    public record CashStatusResponse(
            java.util.List<CashStatusItemResponse> notes
    ) {
    }

    public record CashStatusItemResponse(
            String cashCode,
            UUID cashNoteId,
            long amountUnits,
            long remainingUnits,
            String status
    ) {
    }
}
