package com.iyzipay.domain.subscription.model.entity;

import com.iyzipay.domain.subscription.model.enums.LedgerEntryType;
import com.iyzipay.domain.subscription.model.vo.Money;

import java.time.ZonedDateTime;
import java.time.ZoneId;
import java.util.Objects;

public class LedgerEntry {

    private final String entryId;
    private final String subscriptionReferenceCode;
    private final String billId;
    private final String paymentAttemptId;
    private final LedgerEntryType type;
    private final Money amount;
    private final ZonedDateTime entryTime;
    private final ZonedDateTime effectiveTime;
    private final ZoneId entryZone;
    private final String description;
    private final String referenceId;
    private final String version;

    private LedgerEntry(Builder builder) {
        this.entryId = builder.entryId;
        this.subscriptionReferenceCode = builder.subscriptionReferenceCode;
        this.billId = builder.billId;
        this.paymentAttemptId = builder.paymentAttemptId;
        this.type = builder.type;
        this.amount = builder.amount;
        this.entryTime = builder.entryTime;
        this.effectiveTime = builder.effectiveTime;
        this.entryZone = builder.entryZone;
        this.description = builder.description;
        this.referenceId = builder.referenceId;
        this.version = builder.version;
    }

    public ZonedDateTime getEntryTimeInZone(ZoneId targetZone) {
        return entryTime.withZoneSameInstant(targetZone);
    }

    public ZonedDateTime getEffectiveTimeInZone(ZoneId targetZone) {
        return effectiveTime.withZoneSameInstant(targetZone);
    }

    public String getEntryId() {
        return entryId;
    }

    public String getSubscriptionReferenceCode() {
        return subscriptionReferenceCode;
    }

    public String getBillId() {
        return billId;
    }

    public String getPaymentAttemptId() {
        return paymentAttemptId;
    }

    public LedgerEntryType getType() {
        return type;
    }

    public Money getAmount() {
        return amount;
    }

    public ZonedDateTime getEntryTime() {
        return entryTime;
    }

    public ZonedDateTime getEffectiveTime() {
        return effectiveTime;
    }

    public ZoneId getEntryZone() {
        return entryZone;
    }

    public String getDescription() {
        return description;
    }

    public String getReferenceId() {
        return referenceId;
    }

    public String getVersion() {
        return version;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String entryId;
        private String subscriptionReferenceCode;
        private String billId;
        private String paymentAttemptId;
        private LedgerEntryType type;
        private Money amount;
        private ZonedDateTime entryTime;
        private ZonedDateTime effectiveTime;
        private ZoneId entryZone;
        private String description;
        private String referenceId;
        private String version;

        public Builder entryId(String entryId) {
            this.entryId = entryId;
            return this;
        }

        public Builder subscriptionReferenceCode(String subscriptionReferenceCode) {
            this.subscriptionReferenceCode = subscriptionReferenceCode;
            return this;
        }

        public Builder billId(String billId) {
            this.billId = billId;
            return this;
        }

        public Builder paymentAttemptId(String paymentAttemptId) {
            this.paymentAttemptId = paymentAttemptId;
            return this;
        }

        public Builder type(LedgerEntryType type) {
            this.type = type;
            return this;
        }

        public Builder amount(Money amount) {
            this.amount = amount;
            return this;
        }

        public Builder entryTime(ZonedDateTime entryTime) {
            this.entryTime = entryTime;
            return this;
        }

        public Builder effectiveTime(ZonedDateTime effectiveTime) {
            this.effectiveTime = effectiveTime;
            return this;
        }

        public Builder entryZone(ZoneId entryZone) {
            this.entryZone = entryZone;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder referenceId(String referenceId) {
            this.referenceId = referenceId;
            return this;
        }

        public Builder version(String version) {
            this.version = version;
            return this;
        }

        public LedgerEntry build() {
            if (entryId == null || entryId.isEmpty()) {
                throw new IllegalArgumentException("entryId must not be empty");
            }
            if (amount == null) {
                throw new IllegalArgumentException("amount must not be null");
            }
            if (type == null) {
                throw new IllegalArgumentException("type must not be null");
            }
            if (entryTime == null) {
                entryTime = ZonedDateTime.now();
            }
            if (effectiveTime == null) {
                effectiveTime = entryTime;
            }
            if (entryZone == null) {
                entryZone = entryTime.getZone();
            }
            return new LedgerEntry(this);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        LedgerEntry that = (LedgerEntry) o;
        return entryId.equals(that.entryId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(entryId);
    }
}
