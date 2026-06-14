package com.iyzipay.infrastructure.subscription;

import com.iyzipay.Options;
import com.iyzipay.domain.subscription.model.entity.PlanVersion;
import com.iyzipay.domain.subscription.model.enums.PlanStatus;
import com.iyzipay.domain.subscription.model.vo.Money;
import com.iyzipay.domain.subscription.repository.PlanVersionRepository;
import com.iyzipay.model.subscription.SubscriptionPricingPlan;
import com.iyzipay.model.subscription.enumtype.SubscriptionPaymentInterval;
import com.iyzipay.model.subscription.resource.SubscriptionPricingPlanData;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class PlanVersionResourceAdapter implements PlanVersionRepository {

    private final Options options;
    private final Map<String, PlanVersion> versionCache;
    private final Map<String, List<PlanVersion>> planVersionsCache;

    public PlanVersionResourceAdapter(Options options) {
        this.options = options;
        this.versionCache = new ConcurrentHashMap<>();
        this.planVersionsCache = new ConcurrentHashMap<>();
    }

    @Override
    public Optional<PlanVersion> findByVersionId(String versionId) {
        if (versionCache.containsKey(versionId)) {
            return Optional.of(versionCache.get(versionId));
        }
        return Optional.empty();
    }

    @Override
    public Optional<PlanVersion> findLatestByPlanReferenceCode(String planReferenceCode) {
        try {
            SubscriptionPricingPlan resourcePlan = SubscriptionPricingPlan.retrieve(
                    planReferenceCode, options);

            if (resourcePlan != null && resourcePlan.getSubscriptionPricingPlanData() != null) {
                PlanVersion planVersion = convertToDomain(resourcePlan.getSubscriptionPricingPlanData());
                cachePlanVersion(planVersion);
                return Optional.of(planVersion);
            }
        } catch (Exception e) {
        }

        List<PlanVersion> cached = planVersionsCache.get(planReferenceCode);
        if (cached != null && !cached.isEmpty()) {
            return Optional.of(cached.get(cached.size() - 1));
        }

        return Optional.empty();
    }

    @Override
    public List<PlanVersion> findAllByPlanReferenceCode(String planReferenceCode) {
        List<PlanVersion> cached = planVersionsCache.get(planReferenceCode);
        if (cached != null) {
            return new ArrayList<>(cached);
        }
        return new ArrayList<>();
    }

    @Override
    public Optional<PlanVersion> findByPlanReferenceCodeAndVersion(String planReferenceCode, int version) {
        List<PlanVersion> all = findAllByPlanReferenceCode(planReferenceCode);
        for (PlanVersion pv : all) {
            if (pv.getVersion() == version) {
                return Optional.of(pv);
            }
        }
        return Optional.empty();
    }

    @Override
    public List<PlanVersion> findEffectiveAt(ZonedDateTime dateTime) {
        List<PlanVersion> effective = new ArrayList<>();
        for (PlanVersion planVersion : versionCache.values()) {
            if (planVersion.isEffectiveAt(dateTime)) {
                effective.add(planVersion);
            }
        }
        return effective;
    }

    @Override
    public PlanVersion save(PlanVersion planVersion) {
        versionCache.put(planVersion.getVersionId(), planVersion);

        List<PlanVersion> versions = planVersionsCache.computeIfAbsent(
                planVersion.getPlanReferenceCode(), k -> new ArrayList<>());

        boolean exists = false;
        for (int i = 0; i < versions.size(); i++) {
            if (versions.get(i).getVersion() == planVersion.getVersion()) {
                versions.set(i, planVersion);
                exists = true;
                break;
            }
        }
        if (!exists) {
            versions.add(planVersion);
        }

        return planVersion;
    }

    private PlanVersion convertToDomain(SubscriptionPricingPlanData data) {
        SubscriptionPaymentInterval interval = null;
        try {
            interval = SubscriptionPaymentInterval.valueOf(data.getPaymentInterval());
        } catch (Exception e) {
            interval = SubscriptionPaymentInterval.MONTHLY;
        }

        return PlanVersion.builder()
                .planReferenceCode(data.getReferenceCode())
                .version(1)
                .versionId(data.getReferenceCode() + "-v1")
                .name(data.getName())
                .price(Money.of(data.getPrice(), data.getCurrencyCode()))
                .paymentInterval(interval)
                .paymentIntervalCount(data.getPaymentIntervalCount() != null
                        ? data.getPaymentIntervalCount() : 1)
                .trialPeriodDays(data.getTrialPeriodDays() != null
                        ? data.getTrialPeriodDays() : 0)
                .productReferenceCode(data.getProductReferenceCode())
                .status(convertStatus(data.getStatus()))
                .effectiveFrom(parseDate(data.getCreatedDate()))
                .createdAt(parseDate(data.getCreatedDate()))
                .updatedAt(parseDate(data.getCreatedDate()))
                .build();
    }

    private PlanStatus convertStatus(String status) {
        if (status == null) {
            return PlanStatus.ACTIVE;
        }
        switch (status.toLowerCase()) {
            case "active":
                return PlanStatus.ACTIVE;
            case "inactive":
                return PlanStatus.INACTIVE;
            case "deprecated":
                return PlanStatus.DEPRECATED;
            default:
                return PlanStatus.DRAFT;
        }
    }

    private ZonedDateTime parseDate(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) {
            return ZonedDateTime.now();
        }
        try {
            return ZonedDateTime.parse(dateStr);
        } catch (Exception e) {
            try {
                return ZonedDateTime.parse(dateStr, DateTimeFormatter.ISO_DATE_TIME);
            } catch (Exception e2) {
                return ZonedDateTime.now();
            }
        }
    }

    private void cachePlanVersion(PlanVersion planVersion) {
        versionCache.put(planVersion.getVersionId(), planVersion);

        List<PlanVersion> versions = planVersionsCache.computeIfAbsent(
                planVersion.getPlanReferenceCode(), k -> new ArrayList<>());

        boolean exists = false;
        for (PlanVersion v : versions) {
            if (v.getVersion() == planVersion.getVersion()) {
                exists = true;
                break;
            }
        }
        if (!exists) {
            versions.add(planVersion);
        }
    }
}
