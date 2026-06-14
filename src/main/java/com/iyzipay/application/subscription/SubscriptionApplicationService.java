package com.iyzipay.application.subscription;

import com.iyzipay.domain.subscription.model.aggregate.SubscriptionAggregate;
import com.iyzipay.domain.subscription.model.entity.Bill;
import com.iyzipay.domain.subscription.model.entity.PaymentAttempt;
import com.iyzipay.domain.subscription.model.entity.PlanVersion;
import com.iyzipay.domain.subscription.model.vo.Money;
import com.iyzipay.domain.subscription.service.BillingService;
import com.iyzipay.domain.subscription.service.PaymentRetryService;
import com.iyzipay.domain.subscription.service.PlanVersioningService;
import com.iyzipay.domain.subscription.service.SubscriptionDomainService;
import com.iyzipay.domain.subscription.service.TrialService;
import com.iyzipay.infrastructure.subscription.CallbackSignatureVerifier;
import com.iyzipay.infrastructure.subscription.IdempotencyManager;
import com.iyzipay.infrastructure.subscription.TimeZoneReconciliationService;
import com.iyzipay.model.subscription.enumtype.SubscriptionPaymentInterval;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;

public class SubscriptionApplicationService {

    private final SubscriptionDomainService subscriptionDomainService;
    private final PlanVersioningService planVersioningService;
    private final BillingService billingService;
    private final PaymentRetryService paymentRetryService;
    private final TrialService trialService;
    private final CallbackSignatureVerifier signatureVerifier;
    private final IdempotencyManager idempotencyManager;
    private final TimeZoneReconciliationService reconciliationService;

    public SubscriptionApplicationService(SubscriptionDomainService subscriptionDomainService,
                                          PlanVersioningService planVersioningService,
                                          BillingService billingService,
                                          PaymentRetryService paymentRetryService,
                                          TrialService trialService,
                                          CallbackSignatureVerifier signatureVerifier,
                                          IdempotencyManager idempotencyManager,
                                          TimeZoneReconciliationService reconciliationService) {
        this.subscriptionDomainService = subscriptionDomainService;
        this.planVersioningService = planVersioningService;
        this.billingService = billingService;
        this.paymentRetryService = paymentRetryService;
        this.trialService = trialService;
        this.signatureVerifier = signatureVerifier;
        this.idempotencyManager = idempotencyManager;
        this.reconciliationService = reconciliationService;
    }

    public PlanVersion createPlanVersion(String planReferenceCode,
                                          String name,
                                          BigDecimal price,
                                          String currencyCode,
                                          SubscriptionPaymentInterval paymentInterval,
                                          int paymentIntervalCount,
                                          int trialPeriodDays,
                                          String productReferenceCode,
                                          String description) {
        String idempotencyKey = idempotencyManager.generateKey(
                "create-plan", planReferenceCode, name);

        IdempotencyManager.IdempotencyResult existing = idempotencyManager.getResult(
                idempotencyKey, "CREATE_PLAN_VERSION");

        if (existing.isExists() && existing.getStatus() == IdempotencyManager.IdempotencyStatus.SUCCESS) {
            return planVersioningService.getLatestVersion(planReferenceCode);
        }

        if (!idempotencyManager.tryAcquire(idempotencyKey, "CREATE_PLAN_VERSION")) {
            throw new IllegalStateException("Duplicate request in progress");
        }

        try {
            Money money = Money.of(price, currencyCode);
            PlanVersion result = planVersioningService.createNewVersion(
                    planReferenceCode, name, money, paymentInterval,
                    paymentIntervalCount, trialPeriodDays, productReferenceCode, description);

            idempotencyManager.markSuccess(idempotencyKey, "CREATE_PLAN_VERSION", result.getVersionId());
            return result;
        } catch (Exception e) {
            idempotencyManager.markFailed(idempotencyKey, "CREATE_PLAN_VERSION", e.getMessage());
            throw e;
        }
    }

    public SubscriptionAggregate createSubscription(String referenceCode,
                                                     String customerReferenceCode,
                                                     String planVersionId,
                                                     String currencyCode) {
        ZonedDateTime now = ZonedDateTime.now();
        String idempotencyKey = idempotencyManager.generateKey("create-sub", referenceCode);

        if (!idempotencyManager.tryAcquire(idempotencyKey, "CREATE_SUBSCRIPTION")) {
            IdempotencyManager.IdempotencyResult existing = idempotencyManager.getResult(
                    idempotencyKey, "CREATE_SUBSCRIPTION");
            if (existing.isExists() && existing.getStatus() == IdempotencyManager.IdempotencyStatus.SUCCESS) {
                return subscriptionDomainService.getSubscription(referenceCode);
            }
            throw new IllegalStateException("Duplicate request in progress");
        }

        try {
            SubscriptionAggregate result = subscriptionDomainService.createSubscription(
                    referenceCode, customerReferenceCode, planVersionId, currencyCode, now);

            idempotencyManager.markSuccess(idempotencyKey, "CREATE_SUBSCRIPTION", result.getReferenceCode());
            return result;
        } catch (Exception e) {
            idempotencyManager.markFailed(idempotencyKey, "CREATE_SUBSCRIPTION", e.getMessage());
            throw e;
        }
    }

    public SubscriptionAggregate activateSubscription(String referenceCode) {
        ZonedDateTime now = ZonedDateTime.now();
        String idempotencyKey = idempotencyManager.generateKey("activate-sub", referenceCode);

        if (!idempotencyManager.tryAcquire(idempotencyKey, "ACTIVATE_SUBSCRIPTION")) {
            throw new IllegalStateException("Duplicate request in progress");
        }

        try {
            SubscriptionAggregate result = subscriptionDomainService.activateSubscription(
                    referenceCode, now);
            idempotencyManager.markSuccess(idempotencyKey, "ACTIVATE_SUBSCRIPTION",
                    result.getReferenceCode());
            return result;
        } catch (Exception e) {
            idempotencyManager.markFailed(idempotencyKey, "ACTIVATE_SUBSCRIPTION", e.getMessage());
            throw e;
        }
    }

    public SubscriptionAggregate upgradeSubscription(String referenceCode, String newPlanVersionId) {
        ZonedDateTime now = ZonedDateTime.now();
        String idempotencyKey = idempotencyManager.generateKey(
                "upgrade-sub", referenceCode, newPlanVersionId);

        if (!idempotencyManager.tryAcquire(idempotencyKey, "UPGRADE_SUBSCRIPTION")) {
            throw new IllegalStateException("Duplicate request in progress");
        }

        try {
            SubscriptionAggregate result = subscriptionDomainService.upgradePlan(
                    referenceCode, newPlanVersionId, now);
            idempotencyManager.markSuccess(idempotencyKey, "UPGRADE_SUBSCRIPTION",
                    result.getReferenceCode());
            return result;
        } catch (Exception e) {
            idempotencyManager.markFailed(idempotencyKey, "UPGRADE_SUBSCRIPTION", e.getMessage());
            throw e;
        }
    }

    public SubscriptionAggregate downgradeSubscription(String referenceCode, String newPlanVersionId) {
        ZonedDateTime now = ZonedDateTime.now();
        String idempotencyKey = idempotencyManager.generateKey(
                "downgrade-sub", referenceCode, newPlanVersionId);

        if (!idempotencyManager.tryAcquire(idempotencyKey, "DOWNGRADE_SUBSCRIPTION")) {
            throw new IllegalStateException("Duplicate request in progress");
        }

        try {
            SubscriptionAggregate result = subscriptionDomainService.downgradePlan(
                    referenceCode, newPlanVersionId, now);
            idempotencyManager.markSuccess(idempotencyKey, "DOWNGRADE_SUBSCRIPTION",
                    result.getReferenceCode());
            return result;
        } catch (Exception e) {
            idempotencyManager.markFailed(idempotencyKey, "DOWNGRADE_SUBSCRIPTION", e.getMessage());
            throw e;
        }
    }

    public SubscriptionAggregate cancelSubscription(String referenceCode) {
        ZonedDateTime now = ZonedDateTime.now();
        String idempotencyKey = idempotencyManager.generateKey("cancel-sub", referenceCode);

        if (!idempotencyManager.tryAcquire(idempotencyKey, "CANCEL_SUBSCRIPTION")) {
            throw new IllegalStateException("Duplicate request in progress");
        }

        try {
            SubscriptionAggregate result = subscriptionDomainService.cancelSubscription(
                    referenceCode, now);
            idempotencyManager.markSuccess(idempotencyKey, "CANCEL_SUBSCRIPTION",
                    result.getReferenceCode());
            return result;
        } catch (Exception e) {
            idempotencyManager.markFailed(idempotencyKey, "CANCEL_SUBSCRIPTION", e.getMessage());
            throw e;
        }
    }

    public SubscriptionAggregate startTrial(String subscriptionReferenceCode) {
        ZonedDateTime now = ZonedDateTime.now();
        String idempotencyKey = idempotencyManager.generateKey("start-trial", subscriptionReferenceCode);

        if (!idempotencyManager.tryAcquire(idempotencyKey, "START_TRIAL")) {
            throw new IllegalStateException("Duplicate request in progress");
        }

        try {
            SubscriptionAggregate result = trialService.startTrial(subscriptionReferenceCode, now);
            idempotencyManager.markSuccess(idempotencyKey, "START_TRIAL", result.getReferenceCode());
            return result;
        } catch (Exception e) {
            idempotencyManager.markFailed(idempotencyKey, "START_TRIAL", e.getMessage());
            throw e;
        }
    }

    public SubscriptionAggregate convertTrialToPaid(String subscriptionReferenceCode) {
        ZonedDateTime now = ZonedDateTime.now();
        String idempotencyKey = idempotencyManager.generateKey(
                "convert-trial", subscriptionReferenceCode);

        if (!idempotencyManager.tryAcquire(idempotencyKey, "CONVERT_TRIAL")) {
            throw new IllegalStateException("Duplicate request in progress");
        }

        try {
            SubscriptionAggregate result = trialService.convertTrialToPaid(
                    subscriptionReferenceCode, now);
            idempotencyManager.markSuccess(idempotencyKey, "CONVERT_TRIAL", result.getReferenceCode());
            return result;
        } catch (Exception e) {
            idempotencyManager.markFailed(idempotencyKey, "CONVERT_TRIAL", e.getMessage());
            throw e;
        }
    }

    public SubscriptionAggregate extendTrial(String subscriptionReferenceCode, int additionalDays) {
        ZonedDateTime now = ZonedDateTime.now();
        String idempotencyKey = idempotencyManager.generateKey(
                "extend-trial", subscriptionReferenceCode, String.valueOf(additionalDays));

        if (!idempotencyManager.tryAcquire(idempotencyKey, "EXTEND_TRIAL")) {
            throw new IllegalStateException("Duplicate request in progress");
        }

        try {
            SubscriptionAggregate result = trialService.extendTrial(
                    subscriptionReferenceCode, additionalDays, now);
            idempotencyManager.markSuccess(idempotencyKey, "EXTEND_TRIAL", result.getReferenceCode());
            return result;
        } catch (Exception e) {
            idempotencyManager.markFailed(idempotencyKey, "EXTEND_TRIAL", e.getMessage());
            throw e;
        }
    }

    public Bill generateBill(String subscriptionReferenceCode) {
        ZonedDateTime now = ZonedDateTime.now();
        return billingService.generateBill(subscriptionReferenceCode, now);
    }

    public Bill recalculateBill(String billId) {
        return billingService.recalculateBill(billId);
    }

    public Bill recalculateBillWithProration(String billId,
                                              String newPlanVersionId,
                                              ZonedDateTime changeEffectiveTime) {
        return billingService.recalculateBillWithProration(
                billId, newPlanVersionId, changeEffectiveTime);
    }

    public PaymentAttempt retryPayment(String subscriptionReferenceCode, String billId) {
        ZonedDateTime now = ZonedDateTime.now();
        String idempotencyKey = idempotencyManager.generateKey(
                "retry-payment", billId, String.valueOf(System.currentTimeMillis() / 60000));

        return paymentRetryService.retryPayment(subscriptionReferenceCode, billId, now);
    }

    public void recordPaymentSuccess(String billId, String externalPaymentId,
                                      String subscriptionReferenceCode) {
        ZonedDateTime now = ZonedDateTime.now();
        String idempotencyKey = idempotencyManager.generateKey(
                "payment-success", billId, externalPaymentId);

        if (!idempotencyManager.tryAcquire(idempotencyKey, "PAYMENT_SUCCESS")) {
            IdempotencyManager.IdempotencyResult existing = idempotencyManager.getResult(
                    idempotencyKey, "PAYMENT_SUCCESS");
            if (existing.isExists() && existing.getStatus() == IdempotencyManager.IdempotencyStatus.SUCCESS) {
                return;
            }
            throw new IllegalStateException("Duplicate payment success notification");
        }

        try {
            paymentRetryService.recordPaymentSuccess(
                    billId, externalPaymentId, subscriptionReferenceCode, now);
            idempotencyManager.markSuccess(idempotencyKey, "PAYMENT_SUCCESS", billId);
        } catch (Exception e) {
            idempotencyManager.markFailed(idempotencyKey, "PAYMENT_SUCCESS", e.getMessage());
            throw e;
        }
    }

    public boolean verifyCallbackSignature(Map<String, String> headers, String body) {
        return signatureVerifier.verifySignature(headers, body);
    }

    public boolean verifyWebhookSignature(String payload, String signature, String timestamp) {
        return signatureVerifier.verifyWebhookSignature(payload, signature, timestamp);
    }

    public boolean verifyEventSignature(String eventType, String eventData,
                                         String timestamp, String nonce, String signature) {
        return signatureVerifier.verifyEventSignature(
                eventType, eventData, timestamp, nonce, signature);
    }

    public TimeZoneReconciliationService.ReconciliationResult reconcileTimezone(
            String subscriptionReferenceCode,
            LocalDate date,
            ZoneId sourceZone,
            ZoneId targetZone) {
        return reconciliationService.reconcile(
                subscriptionReferenceCode, date, sourceZone, targetZone);
    }

    public boolean checkTimezoneConsistency(String subscriptionReferenceCode,
                                             LocalDate date,
                                             ZoneId... zones) {
        return reconciliationService.checkConsistency(subscriptionReferenceCode, date, zones);
    }

    public Money getSubscriptionBalance(String referenceCode) {
        return subscriptionDomainService.getCurrentBalance(referenceCode);
    }

    public SubscriptionAggregate getSubscription(String referenceCode) {
        return subscriptionDomainService.getSubscription(referenceCode);
    }

    public PlanVersion getPlanVersion(String versionId) {
        return planVersioningService.getVersionById(versionId);
    }

    public List<PlanVersion> getAllPlanVersions(String planReferenceCode) {
        return planVersioningService.getAllVersions(planReferenceCode);
    }

    public PlanVersion getLatestPlanVersion(String planReferenceCode) {
        return planVersioningService.getLatestVersion(planReferenceCode);
    }

    public List<Bill> getSubscriptionBills(String subscriptionReferenceCode) {
        return billingService.getSubscriptionBills(subscriptionReferenceCode);
    }

    public Bill getBill(String billId) {
        return billingService.getBill(billId);
    }

    public boolean isSubscriptionActive(String referenceCode) {
        return subscriptionDomainService.isSubscriptionActive(referenceCode);
    }

    public boolean isTrialActive(String subscriptionReferenceCode) {
        ZonedDateTime now = ZonedDateTime.now();
        return trialService.isTrialActive(subscriptionReferenceCode, now);
    }

    public long getTrialRemainingDays(String subscriptionReferenceCode) {
        ZonedDateTime now = ZonedDateTime.now();
        return trialService.getTrialRemainingDays(subscriptionReferenceCode, now);
    }
}
