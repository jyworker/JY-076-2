package com.iyzipay.domain.subscription.service;

import com.iyzipay.domain.subscription.model.aggregate.SubscriptionAggregate;
import com.iyzipay.domain.subscription.model.entity.PlanVersion;
import com.iyzipay.domain.subscription.model.enums.TrialStatus;
import com.iyzipay.domain.subscription.repository.SubscriptionRepository;

import java.time.ZonedDateTime;

public class TrialService {

    private final SubscriptionRepository subscriptionRepository;
    private final PlanVersioningService planVersioningService;

    public TrialService(SubscriptionRepository subscriptionRepository,
                       PlanVersioningService planVersioningService) {
        this.subscriptionRepository = subscriptionRepository;
        this.planVersioningService = planVersioningService;
    }

    public SubscriptionAggregate startTrial(String subscriptionReferenceCode, ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(subscriptionReferenceCode);

        if (subscription.getTrialStatus() != TrialStatus.NOT_ELIGIBLE
                && subscription.getTrialStatus() != TrialStatus.NOT_STARTED) {
            throw new IllegalStateException(
                    "Cannot start trial from status: " + subscription.getTrialStatus());
        }

        subscription.activateTrial(now);
        return subscriptionRepository.save(subscription);
    }

    public SubscriptionAggregate convertTrialToPaid(String subscriptionReferenceCode, ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(subscriptionReferenceCode);

        if (!subscription.getTrialStatus().canConvertToPaid()) {
            throw new IllegalStateException(
                    "Cannot convert trial from status: " + subscription.getTrialStatus());
        }

        subscription.convertFromTrialToPaid(now);
        return subscriptionRepository.save(subscription);
    }

    public SubscriptionAggregate endTrial(String subscriptionReferenceCode, ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(subscriptionReferenceCode);
        subscription.endTrial(now);
        return subscriptionRepository.save(subscription);
    }

    public SubscriptionAggregate extendTrial(String subscriptionReferenceCode,
                                            int additionalDays,
                                            ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(subscriptionReferenceCode);

        if (subscription.getTrialStatus() != TrialStatus.IN_TRIAL) {
            throw new IllegalStateException("Can only extend active trial, current status: "
                    + subscription.getTrialStatus());
        }

        int currentTrialDays = subscription.getTrialPeriod().getTrialDays();
        int newTrialDays = currentTrialDays + additionalDays;

        PlanVersion planVersion = subscription.getCurrentPlanVersion();
        PlanVersion extendedPlan = PlanVersion.builder()
                .planReferenceCode(planVersion.getPlanReferenceCode())
                .version(planVersion.getVersion())
                .versionId(planVersion.getVersionId())
                .name(planVersion.getName())
                .price(planVersion.getPrice())
                .paymentInterval(planVersion.getPaymentInterval())
                .paymentIntervalCount(planVersion.getPaymentIntervalCount())
                .trialPeriodDays(newTrialDays)
                .productReferenceCode(planVersion.getProductReferenceCode())
                .status(com.iyzipay.domain.subscription.model.enums.PlanStatus.ACTIVE)
                .effectiveFrom(planVersion.getEffectiveFrom())
                .description("Trial extended by " + additionalDays + " days")
                .createdAt(planVersion.getCreatedAt())
                .updatedAt(now)
                .build();

        com.iyzipay.domain.subscription.model.vo.TrialPeriod newTrialPeriod =
                com.iyzipay.domain.subscription.model.vo.TrialPeriod.create(
                        newTrialDays, subscription.getTrialPeriod().getTrialStartDate());

        SubscriptionAggregate updated = SubscriptionAggregate.builder()
                .referenceCode(subscription.getReferenceCode())
                .customerReferenceCode(subscription.getCustomerReferenceCode())
                .currentPlanVersionId(extendedPlan.getVersionId())
                .currentPlanVersion(extendedPlan)
                .status(subscription.getStatus())
                .phase(subscription.getPhase())
                .trialPeriod(newTrialPeriod)
                .trialStatus(TrialStatus.IN_TRIAL)
                .startDate(subscription.getStartDate())
                .currentPeriodStart(subscription.getCurrentPeriodStart())
                .currentPeriodEnd(newTrialPeriod.getTrialEndDate())
                .canceledAt(subscription.getCanceledAt())
                .currentCycleNumber(subscription.getCurrentCycleNumber())
                .currencyCode(subscription.getCurrencyCode())
                .bills(subscription.getBills())
                .ledgerEntries(subscription.getLedgerEntries())
                .planVersionHistory(subscription.getPlanVersionHistory())
                .createdAt(subscription.getCreatedAt())
                .updatedAt(now)
                .version(subscription.getVersion() + 1)
                .build();

        return subscriptionRepository.save(updated);
    }

    public boolean isTrialActive(String subscriptionReferenceCode, ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(subscriptionReferenceCode);
        return subscription.isInTrial(now);
    }

    public long getTrialRemainingDays(String subscriptionReferenceCode, ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(subscriptionReferenceCode);
        return subscription.getTrialPeriod().getRemainingDays(now);
    }

    private SubscriptionAggregate getSubscription(String referenceCode) {
        return subscriptionRepository.findByReferenceCode(referenceCode)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Subscription not found: " + referenceCode));
    }
}
