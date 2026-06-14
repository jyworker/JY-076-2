package com.iyzipay.domain.subscription.model.entity;

import com.iyzipay.domain.subscription.model.enums.BillStatus;
import com.iyzipay.domain.subscription.model.vo.BillingCycle;
import com.iyzipay.domain.subscription.model.vo.Money;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class Bill {

    private final String billId;
    private final String subscriptionReferenceCode;
    private final String planVersionId;
    private final BillingCycle billingCycle;
    private Money totalAmount;
    private Money paidAmount;
    private BillStatus status;
    private final String currencyCode;
    private final ZonedDateTime dueDate;
    private ZonedDateTime issuedAt;
    private ZonedDateTime paidAt;
    private final List<BillItem> items;
    private final List<PaymentAttempt> paymentAttempts;
    private final ZonedDateTime createdAt;
    private ZonedDateTime updatedAt;

    private Bill(Builder builder) {
        this.billId = builder.billId;
        this.subscriptionReferenceCode = builder.subscriptionReferenceCode;
        this.planVersionId = builder.planVersionId;
        this.billingCycle = builder.billingCycle;
        this.totalAmount = builder.totalAmount;
        this.paidAmount = builder.paidAmount;
        this.status = builder.status;
        this.currencyCode = builder.currencyCode;
        this.dueDate = builder.dueDate;
        this.issuedAt = builder.issuedAt;
        this.paidAt = builder.paidAt;
        this.items = new ArrayList<>(builder.items);
        this.paymentAttempts = new ArrayList<>(builder.paymentAttempts);
        this.createdAt = builder.createdAt;
        this.updatedAt = builder.updatedAt;
    }

    public void issue() {
        if (status != BillStatus.DRAFT) {
            throw new IllegalStateException("Only draft bills can be issued");
        }
        this.status = BillStatus.ISSUED;
        this.issuedAt = ZonedDateTime.now();
        this.updatedAt = ZonedDateTime.now();
    }

    public void markPaid(Money amount) {
        if (!status.isPayable()) {
            throw new IllegalStateException("Bill is not payable: " + status);
        }
        this.paidAmount = paidAmount.add(amount);
        int comparison = paidAmount.compareTo(totalAmount);
        if (comparison >= 0) {
            this.status = BillStatus.PAID;
            this.paidAt = ZonedDateTime.now();
        } else {
            this.status = BillStatus.PARTIALLY_PAID;
        }
        this.updatedAt = ZonedDateTime.now();
    }

    public void markOverdue() {
        if (status == BillStatus.ISSUED) {
            this.status = BillStatus.OVERDUE;
            this.updatedAt = ZonedDateTime.now();
        }
    }

    public void cancel() {
        if (status.isTerminal()) {
            throw new IllegalStateException("Cannot cancel terminal bill: " + status);
        }
        this.status = BillStatus.CANCELED;
        this.updatedAt = ZonedDateTime.now();
    }

    public void recalculate() {
        if (status.isTerminal()) {
            throw new IllegalStateException("Cannot recalculate terminal bill: " + status);
        }
        Money newTotal = Money.zero(currencyCode);
        for (BillItem item : items) {
            newTotal = newTotal.add(item.getAmount());
        }
        this.totalAmount = newTotal;
        this.updatedAt = ZonedDateTime.now();
    }

    public void addPaymentAttempt(PaymentAttempt attempt) {
        this.paymentAttempts.add(attempt);
        this.updatedAt = ZonedDateTime.now();
    }

    public void addItem(BillItem item) {
        if (status.isTerminal()) {
            throw new IllegalStateException("Cannot add item to terminal bill: " + status);
        }
        this.items.add(item);
        recalculate();
    }

    public void replaceItems(List<BillItem> newItems) {
        if (status.isTerminal()) {
            throw new IllegalStateException("Cannot replace items on terminal bill: " + status);
        }
        this.items.clear();
        this.items.addAll(newItems);
        recalculate();
    }

    public int getFailedPaymentAttempts() {
        int count = 0;
        for (PaymentAttempt attempt : paymentAttempts) {
            if (attempt.getStatus().isFailure()) {
                count++;
            }
        }
        return count;
    }

    public boolean canRetryPayment() {
        return status.isPayable() && getFailedPaymentAttempts() < 5;
    }

    public Money getOutstandingAmount() {
        return totalAmount.subtract(paidAmount);
    }

    public boolean isOverdue(ZonedDateTime now) {
        return status == BillStatus.OVERDUE
                || (status == BillStatus.ISSUED && dueDate != null && now.isAfter(dueDate));
    }

    public String getBillId() {
        return billId;
    }

    public String getSubscriptionReferenceCode() {
        return subscriptionReferenceCode;
    }

    public String getPlanVersionId() {
        return planVersionId;
    }

    public BillingCycle getBillingCycle() {
        return billingCycle;
    }

    public Money getTotalAmount() {
        return totalAmount;
    }

    public Money getPaidAmount() {
        return paidAmount;
    }

    public BillStatus getStatus() {
        return status;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public ZonedDateTime getDueDate() {
        return dueDate;
    }

    public ZonedDateTime getIssuedAt() {
        return issuedAt;
    }

    public ZonedDateTime getPaidAt() {
        return paidAt;
    }

    public List<BillItem> getItems() {
        return Collections.unmodifiableList(items);
    }

    public List<PaymentAttempt> getPaymentAttempts() {
        return Collections.unmodifiableList(paymentAttempts);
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
        private String billId;
        private String subscriptionReferenceCode;
        private String planVersionId;
        private BillingCycle billingCycle;
        private Money totalAmount;
        private Money paidAmount;
        private BillStatus status = BillStatus.DRAFT;
        private String currencyCode;
        private ZonedDateTime dueDate;
        private ZonedDateTime issuedAt;
        private ZonedDateTime paidAt;
        private List<BillItem> items = new ArrayList<>();
        private List<PaymentAttempt> paymentAttempts = new ArrayList<>();
        private ZonedDateTime createdAt;
        private ZonedDateTime updatedAt;

        public Builder billId(String billId) {
            this.billId = billId;
            return this;
        }

        public Builder subscriptionReferenceCode(String subscriptionReferenceCode) {
            this.subscriptionReferenceCode = subscriptionReferenceCode;
            return this;
        }

        public Builder planVersionId(String planVersionId) {
            this.planVersionId = planVersionId;
            return this;
        }

        public Builder billingCycle(BillingCycle billingCycle) {
            this.billingCycle = billingCycle;
            return this;
        }

        public Builder totalAmount(Money totalAmount) {
            this.totalAmount = totalAmount;
            return this;
        }

        public Builder paidAmount(Money paidAmount) {
            this.paidAmount = paidAmount;
            return this;
        }

        public Builder status(BillStatus status) {
            this.status = status;
            return this;
        }

        public Builder currencyCode(String currencyCode) {
            this.currencyCode = currencyCode;
            return this;
        }

        public Builder dueDate(ZonedDateTime dueDate) {
            this.dueDate = dueDate;
            return this;
        }

        public Builder issuedAt(ZonedDateTime issuedAt) {
            this.issuedAt = issuedAt;
            return this;
        }

        public Builder paidAt(ZonedDateTime paidAt) {
            this.paidAt = paidAt;
            return this;
        }

        public Builder items(List<BillItem> items) {
            this.items = items;
            return this;
        }

        public Builder paymentAttempts(List<PaymentAttempt> paymentAttempts) {
            this.paymentAttempts = paymentAttempts;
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

        public Bill build() {
            if (billId == null || billId.isEmpty()) {
                throw new IllegalArgumentException("billId must not be empty");
            }
            if (totalAmount == null) {
                throw new IllegalArgumentException("totalAmount must not be null");
            }
            if (paidAmount == null) {
                paidAmount = Money.zero(totalAmount.getCurrencyCode());
            }
            if (currencyCode == null) {
                currencyCode = totalAmount.getCurrencyCode();
            }
            return new Bill(this);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Bill bill = (Bill) o;
        return billId.equals(bill.billId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(billId);
    }
}
