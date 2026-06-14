package com.iyzipay.domain.subscription.service;

import com.iyzipay.domain.subscription.model.entity.PlanVersion;
import com.iyzipay.domain.subscription.model.enums.PlanStatus;
import com.iyzipay.domain.subscription.model.vo.Money;
import com.iyzipay.domain.subscription.repository.PlanVersionRepository;
import com.iyzipay.model.subscription.enumtype.SubscriptionPaymentInterval;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class PlanVersioningService {

    private final PlanVersionRepository planVersionRepository;

    public PlanVersioningService(PlanVersionRepository planVersionRepository) {
        this.planVersionRepository = planVersionRepository;
    }

    public PlanVersion createNewVersion(String planReferenceCode,
                                         String name,
                                         Money price,
                                         SubscriptionPaymentInterval paymentInterval,
                                         int paymentIntervalCount,
                                         int trialPeriodDays,
                                         String productReferenceCode,
                                         String description) {

        Optional<PlanVersion> currentLatest = planVersionRepository
                .findLatestByPlanReferenceCode(planReferenceCode);

        int nextVersion = 1;
        ZonedDateTime effectiveFrom = ZonedDateTime.now();

        if (currentLatest.isPresent()) {
            PlanVersion current = currentLatest.get();
            nextVersion = current.getVersion() + 1;

            if (current.getStatus() == PlanStatus.ACTIVE) {
                deprecatePlanVersion(current, effectiveFrom);
            }
        }

        PlanVersion newVersion = PlanVersion.builder()
                .planReferenceCode(planReferenceCode)
                .version(nextVersion)
                .versionId(generateVersionId(planReferenceCode, nextVersion))
                .name(name)
                .price(price)
                .paymentInterval(paymentInterval)
                .paymentIntervalCount(paymentIntervalCount)
                .trialPeriodDays(trialPeriodDays)
                .productReferenceCode(productReferenceCode)
                .status(PlanStatus.ACTIVE)
                .effectiveFrom(effectiveFrom)
                .description(description)
                .createdAt(ZonedDateTime.now())
                .updatedAt(ZonedDateTime.now())
                .build();

        return planVersionRepository.save(newVersion);
    }

    public PlanVersion getLatestVersion(String planReferenceCode) {
        return planVersionRepository.findLatestByPlanReferenceCode(planReferenceCode)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No plan version found for: " + planReferenceCode));
    }

    public PlanVersion getVersion(String planReferenceCode, int version) {
        return planVersionRepository.findByPlanReferenceCodeAndVersion(planReferenceCode, version)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Plan version not found: " + planReferenceCode + " v" + version));
    }

    public List<PlanVersion> getAllVersions(String planReferenceCode) {
        return planVersionRepository.findAllByPlanReferenceCode(planReferenceCode);
    }

    public PlanVersion getVersionById(String versionId) {
        return planVersionRepository.findByVersionId(versionId)
                .orElseThrow(() -> new IllegalArgumentException("Plan version not found: " + versionId));
    }

    public boolean isVersionActive(String planReferenceCode, int version) {
        Optional<PlanVersion> planVersion = planVersionRepository
                .findByPlanReferenceCodeAndVersion(planReferenceCode, version);
        return planVersion.isPresent() && planVersion.get().getStatus() == PlanStatus.ACTIVE;
    }

    public List<PlanVersion> getEffectivePlans(ZonedDateTime atTime) {
        return planVersionRepository.findEffectiveAt(atTime);
    }

    public void deprecateVersion(String planReferenceCode, int version) {
        PlanVersion planVersion = getVersion(planReferenceCode, version);
        deprecatePlanVersion(planVersion, ZonedDateTime.now());
    }

    private void deprecatePlanVersion(PlanVersion planVersion, ZonedDateTime effectiveTo) {
        PlanVersion deprecated = PlanVersion.builder()
                .planReferenceCode(planVersion.getPlanReferenceCode())
                .version(planVersion.getVersion())
                .versionId(planVersion.getVersionId())
                .name(planVersion.getName())
                .price(planVersion.getPrice())
                .paymentInterval(planVersion.getPaymentInterval())
                .paymentIntervalCount(planVersion.getPaymentIntervalCount())
                .trialPeriodDays(planVersion.getTrialPeriodDays())
                .productReferenceCode(planVersion.getProductReferenceCode())
                .status(PlanStatus.DEPRECATED)
                .effectiveFrom(planVersion.getEffectiveFrom())
                .effectiveTo(effectiveTo)
                .description(planVersion.getDescription())
                .createdAt(planVersion.getCreatedAt())
                .updatedAt(ZonedDateTime.now())
                .build();

        planVersionRepository.save(deprecated);
    }

    private String generateVersionId(String planReferenceCode, int version) {
        return planReferenceCode + "-v" + version + "-" + UUID.randomUUID().toString().substring(0, 8);
    }
}
