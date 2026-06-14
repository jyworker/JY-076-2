package com.iyzipay.domain.subscription.model.entity;

import com.iyzipay.domain.subscription.model.enums.PlanStatus;
import com.iyzipay.domain.subscription.model.vo.Money;
import com.iyzipay.model.subscription.enumtype.SubscriptionPaymentInterval;

import java.time.ZonedDateTime;
import java.util.Objects;

public class PlanVersion {

    private final String planReferenceCode;
    private final int version;
    private final String versionId;
    private final String name;
    private final Money price;
    private final SubscriptionPaymentInterval paymentInterval;
    private final int paymentIntervalCount;
    private final int trialPeriodDays;
    private final String productReferenceCode;
    private final PlanStatus status;
    private final ZonedDateTime effectiveFrom;
    private final ZonedDateTime effectiveTo;
    private final String description;
    private final ZonedDateTime createdAt;
    private final ZonedDateTime updatedAt;

    private PlanVersion(Builder builder) {
        this.planReferenceCode = builder.planReferenceCode;
        this.version = builder.version;
        this.versionId = builder.versionId;
        this.name = builder.name;
        this.price = builder.price;
        this.paymentInterval = builder.paymentInterval;
        this.paymentIntervalCount = builder.paymentIntervalCount;
        this.trialPeriodDays = builder.trialPeriodDays;
        this.productReferenceCode = builder.productReferenceCode;
        this.status = builder.status;
        this.effectiveFrom = builder.effectiveFrom;
        this.effectiveTo = builder.effectiveTo;
        this.description = builder.description;
        this.createdAt = builder.createdAt;
        this.updatedAt = builder.updatedAt;
    }

    public boolean isEffectiveAt(ZonedDateTime dateTime) {
        if (effectiveFrom != null && dateTime.isBefore(effectiveFrom)) {
            return false;
        }
        if (effectiveTo != null && !dateTime.isBefore(effectiveTo)) {
            return false;
        }
        return status == PlanStatus.ACTIVE;
    }

    public boolean isLatest() {
        return effectiveTo == null && status == PlanStatus.ACTIVE;
    }

    public boolean hasTrial() {
        return trialPeriodDays > 0;
    }

    public Money getPrice() {
        return price;
    }

    public String getPlanReferenceCode() {
        return planReferenceCode;
    }

    public int getVersion() {
        return version;
    }

    public String getVersionId() {
        return versionId;
    }

    public String getName() {
        return name;
    }

    public SubscriptionPaymentInterval getPaymentInterval() {
        return paymentInterval;
    }

    public int getPaymentIntervalCount() {
        return paymentIntervalCount;
    }

    public int getTrialPeriodDays() {
        return trialPeriodDays;
    }

    public String getProductReferenceCode() {
        return productReferenceCode;
    }

    public PlanStatus getStatus() {
        return status;
    }

    public ZonedDateTime getEffectiveFrom() {
        return effectiveFrom;
    }

    public ZonedDateTime getEffectiveTo() {
        return effectiveTo;
    }

    public String getDescription() {
        return description;
    }

    public ZonedDateTime getCreatedAt() {
        return createdAt;
    }

    public ZonedDateTime getUpdatedAt() {
        return updatedAt;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String planReferenceCode;
        private int version;
        private String versionId;
        private String name;
        private Money price;
        private SubscriptionPaymentInterval paymentInterval;
        private int paymentIntervalCount = 1;
        private int trialPeriodDays = 0;
        private String productReferenceCode;
        private PlanStatus status = PlanStatus.DRAFT;
        private ZonedDateTime effectiveFrom;
        private ZonedDateTime effectiveTo;
        private String description;
        private ZonedDateTime createdAt;
        private ZonedDateTime updatedAt;

        public Builder planReferenceCode(String planReferenceCode) {
            this.planReferenceCode = planReferenceCode;
            return this;
        }

        public Builder version(int version) {
            this.version = version;
            return this;
        }

        public Builder versionId(String versionId) {
            this.versionId = versionId;
            return this;
        }

        public Builder name(String name) {
            this.name = name;
            return this;
        }

        public Builder price(Money price) {
            this.price = price;
            return this;
        }

        public Builder paymentInterval(SubscriptionPaymentInterval paymentInterval) {
            this.paymentInterval = paymentInterval;
            return this;
        }

        public Builder paymentIntervalCount(int paymentIntervalCount) {
            this.paymentIntervalCount = paymentIntervalCount;
            return this;
        }

        public Builder trialPeriodDays(int trialPeriodDays) {
            this.trialPeriodDays = trialPeriodDays;
            return this;
        }

        public Builder productReferenceCode(String productReferenceCode) {
            this.productReferenceCode = productReferenceCode;
            return this;
        }

        public Builder status(PlanStatus status) {
            this.status = status;
            return this;
        }

        public Builder effectiveFrom(ZonedDateTime effectiveFrom) {
            this.effectiveFrom = effectiveFrom;
            return this;
        }

        public Builder effectiveTo(ZonedDateTime effectiveTo) {
            this.effectiveTo = effectiveTo;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder createdAt(ZonedDateTime createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public Builder updatedAt(ZonedDateTime updatedAt) {
            this.updatedAt = updatedAt;
            return this;
        }

        public PlanVersion build() {
            if (planReferenceCode == null || planReferenceCode.isEmpty()) {
                throw new IllegalArgumentException("planReferenceCode must not be empty");
            }
            if (price == null) {
                throw new IllegalArgumentException("price must not be null");
            }
            if (paymentInterval == null) {
                throw new IllegalArgumentException("paymentInterval must not be null");
            }
            return new PlanVersion(this);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PlanVersion that = (PlanVersion) o;
        return version == that.version && planReferenceCode.equals(that.planReferenceCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(planReferenceCode, version);
    }
}
