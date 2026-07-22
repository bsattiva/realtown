package com.realworld.financeback;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal")
public class InternalBenefitsController {
    private final InternalTokenGuard tokenGuard;
    private final BenefitService benefitService;

    public InternalBenefitsController(InternalTokenGuard tokenGuard, BenefitService benefitService) {
        this.tokenGuard = tokenGuard;
        this.benefitService = benefitService;
    }

    @PostMapping("/benefits/residential-welcome-package")
    public FinanceAccountSummaryResponse grantResidentialWelcomePackage(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @Valid @RequestBody ResidentialWelcomePackageRequest request
    ) {
        tokenGuard.requireValid(token);
        return benefitService.grantResidentialWelcomePackage(
                request.bankId(),
                request.userUuid(),
                request.createdByUserUuid()
        );
    }

    @PostMapping("/benefits/residential-welcome-package/reclaim-for-account-deletion")
    public FinanceAccountSummaryResponse reclaimResidentialWelcomePackageForAccountDeletion(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @Valid @RequestBody AccountDeletionReclaimRequest request
    ) {
        tokenGuard.requireValid(token);
        return benefitService.reclaimResidentialWelcomePackageForAccountDeletion(
                request.bankId(),
                request.userUuid(),
                request.createdByUserUuid()
        );
    }

    @PostMapping("/benefits/admin-central-bank-grant")
    public AdminCentralBankGrantResponse grantCentralBankMoneyToUser(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @Valid @RequestBody AdminCentralBankGrantRequest request
    ) {
        tokenGuard.requireValid(token);
        return benefitService.grantCentralBankMoneyToUser(
                request.bankId(),
                request.userUuid(),
                request.amountUnits(),
                request.createdByUserUuid()
        );
    }

    @GetMapping("/accounts/{bankId}/owners/{ownerUuid}/summary")
    public FinanceAccountSummaryResponse accountSummary(
            @RequestHeader(value = InternalTokenGuard.HEADER, required = false) String token,
            @PathVariable String bankId,
            @PathVariable UUID ownerUuid
    ) {
        tokenGuard.requireValid(token);
        return benefitService.summary(bankId, ownerUuid);
    }
}
