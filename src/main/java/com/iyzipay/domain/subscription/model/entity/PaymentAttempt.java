package com.iyzipay.domain.subscription.model.entity;

import com.iyzipay.domain.subscription.model.enums.PaymentStatus;
import com.iyzipay.domain.subscription.model.vo.Money;

import java.time.ZonedDateTime;
import java.util.Objects;

public class PaymentAttempt {

    private final String attemptId;
    private final String billId;
    private final String subscriptionReferenceCode;
    private final Money amount;
    private PaymentStatus status;
    private final int attemptNumber;
    private final String paymentMethod;
    private String externalPaymentId;
    private String failureReason;
    private String failureCode;
    private final ZonedDateTime attemptedAt;
    private ZonedDateTime completedAt;
    private final ZonedDateTime nextRetryAt;
    private final String idempotencyKey;

    private PaymentAttempt(Builder builder) {
        this.attemptId = builder.attemptId;
        this.billId = builder.billId;
        this.subscriptionReferenceCode = builder.subscriptionReferenceCode;
        this.amount = builder.amount;
        this.status = builder.status;
        this.attemptNumber = builder.attemptNumber;
        this.paymentMethod = builder.paymentMethod;
        this.externalPaymentId = builder.externalPaymentId;
        this.failureReason = builder.failureReason;
        this.failureCode = builder.failureCode;
        this.attemptedAt = builder.attemptedAt;
        this.completedAt = builder.completedAt;
        this.nextRetryAt = builder.nextRetryAt;
        this.idempotencyKey = builder.idempotencyKey;
    }

    public void markSuccess(String externalPaymentId) {
        if (status != PaymentStatus.PENDING && status != PaymentStatus.PROCESSING) {
            throw new IllegalStateException("Cannot mark success from status: " + status);
        }
        this.status = PaymentStatus.SUCCESS;
        this.externalPaymentId = externalPaymentId;
        this.completedAt = ZonedDateTime.now();
    }

    public void markFailed(String failureCode, String failureReason) {
        if (status != PaymentStatus.PENDING && status != PaymentStatus.PROCESSING) {
            throw new IllegalStateException("Cannot mark failed from status: " + status);
        }
        this.status = PaymentStatus.FAILED;
        this.failureCode = failureCode;
        this.failureReason = failureReason;
        this.completedAt = ZonedDateTime.now();
    }

    public void markProcessing() {
        if (status != PaymentStatus.PENDING) {
            throw new IllegalStateException("Cannot mark processing from status: " + status);
        }
        this.status = PaymentStatus.PROCESSING;
    }

    public boolean isRetryable() {
        return status == PaymentStatus.FAILED && attemptNumber < 5;
    }

    public boolean canRetryAt(ZonedDateTime now) {
        return isRetryable() && nextRetryAt != null && !now.isBefore(nextRetryAt);
    }

    public String getAttemptId() {
        return attemptId;
    }

    public String getBillId() {
        return billId;
    }

    public String getSubscriptionReferenceCode() {
        return subscriptionReferenceCode;
    }

    public Money getAmount() {
        return amount;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public int getAttemptNumber() {
        return attemptNumber;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public String getExternalPaymentId() {
        return externalPaymentId;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public String getFailureCode() {
        return failureCode;
    }

    public ZonedDateTime getAttemptedAt() {
        return attemptedAt;
    }

    public ZonedDateTime getCompletedAt() {
        return completedAt;
    }

    public ZonedDateTime getNextRetryAt() {
        return nextRetryAt;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String attemptId;
        private String billId;
        private String subscriptionReferenceCode;
        private Money amount;
        private PaymentStatus status = PaymentStatus.PENDING;
        private int attemptNumber = 1;
        private String paymentMethod;
        private String externalPaymentId;
        private String failureReason;
        private String failureCode;
        private ZonedDateTime attemptedAt;
        private ZonedDateTime completedAt;
        private ZonedDateTime nextRetryAt;
        private String idempotencyKey;

        public Builder attemptId(String attemptId) {
            this.attemptId = attemptId;
            return this;
        }

        public Builder billId(String billId) {
            this.billId = billId;
            return this;
        }

        public Builder subscriptionReferenceCode(String subscriptionReferenceCode) {
            this.subscriptionReferenceCode = subscriptionReferenceCode;
            return this;
        }

        public Builder amount(Money amount) {
            this.amount = amount;
            return this;
        }

        public Builder status(PaymentStatus status) {
            this.status = status;
            return this;
        }

        public Builder attemptNumber(int attemptNumber) {
            this.attemptNumber = attemptNumber;
            return this;
        }

        public Builder paymentMethod(String paymentMethod) {
            this.paymentMethod = paymentMethod;
            return this;
        }

        public Builder externalPaymentId(String externalPaymentId) {
            this.externalPaymentId = externalPaymentId;
            return this;
        }

        public Builder failureReason(String failureReason) {
            this.failureReason = failureReason;
            return this;
        }

        public Builder failureCode(String failureCode) {
            this.failureCode = failureCode;
            return this;
        }

        public Builder attemptedAt(ZonedDateTime attemptedAt) {
            this.attemptedAt = attemptedAt;
            return this;
        }

        public Builder completedAt(ZonedDateTime completedAt) {
            this.completedAt = completedAt;
            return this;
        }

        public Builder nextRetryAt(ZonedDateTime nextRetryAt) {
            this.nextRetryAt = nextRetryAt;
            return this;
        }

        public Builder idempotencyKey(String idempotencyKey) {
            this.idempotencyKey = idempotencyKey;
            return this;
        }

        public PaymentAttempt build() {
            if (attemptId == null || attemptId.isEmpty()) {
                throw new IllegalArgumentException("attemptId must not be empty");
            }
            if (amount == null) {
                throw new IllegalArgumentException("amount must not be null");
            }
            if (attemptedAt == null) {
                attemptedAt = ZonedDateTime.now();
            }
            return new PaymentAttempt(this);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PaymentAttempt that = (PaymentAttempt) o;
        return attemptId.equals(that.attemptId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(attemptId);
    }
}
