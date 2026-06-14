package com.iyzipay.domain.subscription.service;

import com.iyzipay.domain.subscription.model.aggregate.SubscriptionAggregate;
import com.iyzipay.domain.subscription.model.entity.PlanVersion;
import com.iyzipay.domain.subscription.model.vo.Money;
import com.iyzipay.domain.subscription.repository.SubscriptionRepository;
import com.iyzipay.model.subscription.enumtype.SubscriptionStatus;

import java.time.ZonedDateTime;

public class SubscriptionDomainService {

    private final SubscriptionRepository subscriptionRepository;
    private final PlanVersioningService planVersioningService;
    private final BillingService billingService;

    public SubscriptionDomainService(SubscriptionRepository subscriptionRepository,
                                     PlanVersioningService planVersioningService,
                                     BillingService billingService) {
        this.subscriptionRepository = subscriptionRepository;
        this.planVersioningService = planVersioningService;
        this.billingService = billingService;
    }

    public SubscriptionAggregate createSubscription(String referenceCode,
                                                    String customerReferenceCode,
                                                    String planVersionId,
                                                    String currencyCode,
                                                    ZonedDateTime now) {
        PlanVersion planVersion = planVersioningService.getVersionById(planVersionId);

        SubscriptionAggregate subscription = SubscriptionAggregate.builder()
                .referenceCode(referenceCode)
                .customerReferenceCode(customerReferenceCode)
                .currentPlanVersionId(planVersionId)
                .currentPlanVersion(planVersion)
                .status(SubscriptionStatus.PENDING)
                .currencyCode(currencyCode != null ? currencyCode : planVersion.getPrice().getCurrencyCode())
                .createdAt(now)
                .updatedAt(now)
                .version(0)
                .build();

        return subscriptionRepository.save(subscription);
    }

    public SubscriptionAggregate activateSubscription(String referenceCode, ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(referenceCode);

        if (subscription.getStatus() != SubscriptionStatus.PENDING) {
            throw new IllegalStateException(
                    "Cannot activate subscription from status: " + subscription.getStatus());
        }

        PlanVersion planVersion = subscription.getCurrentPlanVersion();

        if (planVersion.hasTrial()) {
            subscription.activateTrial(now);
        } else {
            subscription.activatePaid(now);
        }

        return subscriptionRepository.save(subscription);
    }

    public SubscriptionAggregate upgradePlan(String referenceCode,
                                             String newPlanVersionId,
                                             ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(referenceCode);
        PlanVersion newPlanVersion = planVersioningService.getVersionById(newPlanVersionId);

        subscription.upgradePlan(newPlanVersion, now);
        return subscriptionRepository.save(subscription);
    }

    public SubscriptionAggregate downgradePlan(String referenceCode,
                                               String newPlanVersionId,
                                               ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(referenceCode);
        PlanVersion newPlanVersion = planVersioningService.getVersionById(newPlanVersionId);

        subscription.downgradePlan(newPlanVersion, now);
        return subscriptionRepository.save(subscription);
    }

    public SubscriptionAggregate cancelSubscription(String referenceCode, ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(referenceCode);
        subscription.cancel(now);
        return subscriptionRepository.save(subscription);
    }

    public SubscriptionAggregate getSubscription(String referenceCode) {
        return subscriptionRepository.findByReferenceCode(referenceCode)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Subscription not found: " + referenceCode));
    }

    public Money getCurrentBalance(String referenceCode) {
        SubscriptionAggregate subscription = getSubscription(referenceCode);
        return subscription.getCurrentBalance();
    }

    public boolean isSubscriptionActive(String referenceCode) {
        try {
            SubscriptionAggregate subscription = getSubscription(referenceCode);
            return subscription.getStatus() == SubscriptionStatus.ACTIVE;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
