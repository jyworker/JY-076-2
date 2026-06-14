package com.iyzipay.domain.subscription.model.entity;

import com.iyzipay.domain.subscription.model.enums.BillStatus;
import com.iyzipay.domain.subscription.model.enums.LedgerEntryType;
import com.iyzipay.domain.subscription.model.vo.Money;

import java.util.Objects;

public class BillItem {

    private final String itemId;
    private final String description;
    private final Money amount;
    private final int quantity;
    private final LedgerEntryType type;
    private final String relatedBillItemId;

    private BillItem(Builder builder) {
        this.itemId = builder.itemId;
        this.description = builder.description;
        this.amount = builder.amount;
        this.quantity = builder.quantity;
        this.type = builder.type;
        this.relatedBillItemId = builder.relatedBillItemId;
    }

    public Money getTotalAmount() {
        return amount.multiply(quantity);
    }

    public Money getAmount() {
        return amount;
    }

    public String getItemId() {
        return itemId;
    }

    public String getDescription() {
        return description;
    }

    public int getQuantity() {
        return quantity;
    }

    public LedgerEntryType getType() {
        return type;
    }

    public String getRelatedBillItemId() {
        return relatedBillItemId;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String itemId;
        private String description;
        private Money amount;
        private int quantity = 1;
        private LedgerEntryType type = LedgerEntryType.CHARGE;
        private String relatedBillItemId;

        public Builder itemId(String itemId) {
            this.itemId = itemId;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder amount(Money amount) {
            this.amount = amount;
            return this;
        }

        public Builder quantity(int quantity) {
            this.quantity = quantity;
            return this;
        }

        public Builder type(LedgerEntryType type) {
            this.type = type;
            return this;
        }

        public Builder relatedBillItemId(String relatedBillItemId) {
            this.relatedBillItemId = relatedBillItemId;
            return this;
        }

        public BillItem build() {
            if (itemId == null || itemId.isEmpty()) {
                throw new IllegalArgumentException("itemId must not be empty");
            }
            if (amount == null) {
                throw new IllegalArgumentException("amount must not be null");
            }
            return new BillItem(this);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        BillItem billItem = (BillItem) o;
        return itemId.equals(billItem.itemId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(itemId);
    }
}
