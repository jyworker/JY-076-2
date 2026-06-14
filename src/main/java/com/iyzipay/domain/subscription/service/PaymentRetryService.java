package com.iyzipay.domain.subscription.service;

import com.iyzipay.domain.subscription.model.aggregate.SubscriptionAggregate;
import com.iyzipay.domain.subscription.model.entity.Bill;
import com.iyzipay.domain.subscription.model.entity.PaymentAttempt;
import com.iyzipay.domain.subscription.model.enums.PaymentStatus;
import com.iyzipay.domain.subscription.repository.BillRepository;
import com.iyzipay.domain.subscription.repository.SubscriptionRepository;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class PaymentRetryService {

    private static final int MAX_RETRY_ATTEMPTS = 5;
    private static final long[] RETRY_INTERVALS_MINUTES = {5, 30, 120, 360, 720};

    private final SubscriptionRepository subscriptionRepository;
    private final BillRepository billRepository;

    public PaymentRetryService(SubscriptionRepository subscriptionRepository,
                              BillRepository billRepository) {
        this.subscriptionRepository = subscriptionRepository;
        this.billRepository = billRepository;
    }

    public PaymentAttempt retryPayment(String subscriptionReferenceCode,
                                       String billId,
                                       ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(subscriptionReferenceCode);
        Bill bill = getBill(billId);

        if (!bill.canRetryPayment()) {
            throw new IllegalStateException("Bill cannot be retried: " + billId);
        }

        int attemptNumber = bill.getFailedPaymentAttempts() + 1;

        if (attemptNumber > MAX_RETRY_ATTEMPTS) {
            throw new IllegalStateException("Max retry attempts reached for bill: " + billId);
        }

        ZonedDateTime nextRetryAt = calculateNextRetryTime(attemptNumber, now);
        String idempotencyKey = generateIdempotencyKey(billId, attemptNumber);

        PaymentAttempt attempt = PaymentAttempt.builder()
                .attemptId(UUID.randomUUID().toString())
                .billId(billId)
                .subscriptionReferenceCode(subscriptionReferenceCode)
                .amount(bill.getOutstandingAmount())
                .status(PaymentStatus.PENDING)
                .attemptNumber(attemptNumber)
                .idempotencyKey(idempotencyKey)
                .attemptedAt(now)
                .nextRetryAt(nextRetryAt)
                .build();

        bill.addPaymentAttempt(attempt);
        billRepository.save(bill);

        return attempt;
    }

    public List<Bill> findBillsToRetry(ZonedDateTime now) {
        List<Bill> billsToRetry = new ArrayList<>();
        List<Bill> allRetryable = billRepository.findBillsToRetry();

        for (Bill bill : allRetryable) {
            PaymentAttempt lastAttempt = getLastAttempt(bill);
            if (lastAttempt == null || lastAttempt.canRetryAt(now)) {
                billsToRetry.add(bill);
            }
        }

        return billsToRetry;
    }

    public int calculateRetryBackoffMinutes(int attemptNumber) {
        if (attemptNumber <= 0 || attemptNumber > RETRY_INTERVALS_MINUTES.length) {
            return -1;
        }
        return (int) RETRY_INTERVALS_MINUTES[attemptNumber - 1];
    }

    public ZonedDateTime calculateNextRetryTime(int attemptNumber, ZonedDateTime from) {
        int backoffMinutes = calculateRetryBackoffMinutes(attemptNumber);
        if (backoffMinutes < 0) {
            return null;
        }
        return from.plusMinutes(backoffMinutes);
    }

    public boolean canRetry(String billId) {
        Bill bill = getBill(billId);
        return bill.canRetryPayment();
    }

    public int getRemainingRetryAttempts(String billId) {
        Bill bill = getBill(billId);
        return MAX_RETRY_ATTEMPTS - bill.getFailedPaymentAttempts();
    }

    public PaymentAttempt recordPaymentSuccess(String billId,
                                               String externalPaymentId,
                                               String subscriptionReferenceCode,
                                               ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(subscriptionReferenceCode);
        Bill bill = getBill(billId);

        PaymentAttempt lastAttempt = getLastAttempt(bill);
        if (lastAttempt != null) {
            lastAttempt.markSuccess(externalPaymentId);
        }

        subscription.recordPaymentSuccess(billId, externalPaymentId, bill.getOutstandingAmount(), now);

        billRepository.save(bill);
        subscriptionRepository.save(subscription);

        return lastAttempt;
    }

    public PaymentAttempt recordPaymentFailure(String billId,
                                               String failureCode,
                                               String failureReason,
                                               String subscriptionReferenceCode,
                                               ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(subscriptionReferenceCode);
        Bill bill = getBill(billId);

        PaymentAttempt lastAttempt = getLastAttempt(bill);
        if (lastAttempt != null) {
            lastAttempt.markFailed(failureCode, failureReason);
        }

        subscription.recordPaymentFailure(billId, failureCode, failureReason, now);

        billRepository.save(bill);
        subscriptionRepository.save(subscription);

        return lastAttempt;
    }

    public String generateIdempotencyKey(String billId, int attemptNumber) {
        return "PAY-" + billId + "-" + attemptNumber + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private PaymentAttempt getLastAttempt(Bill bill) {
        List<PaymentAttempt> attempts = bill.getPaymentAttempts();
        if (attempts.isEmpty()) {
            return null;
        }
        return attempts.get(attempts.size() - 1);
    }

    private SubscriptionAggregate getSubscription(String referenceCode) {
        return subscriptionRepository.findByReferenceCode(referenceCode)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Subscription not found: " + referenceCode));
    }

    private Bill getBill(String billId) {
        return billRepository.findByBillId(billId)
                .orElseThrow(() -> new IllegalArgumentException("Bill not found: " + billId));
    }

    public static int getMaxRetryAttempts() {
        return MAX_RETRY_ATTEMPTS;
    }
}
