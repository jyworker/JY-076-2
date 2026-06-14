package com.iyzipay.domain.subscription.model.enums;

public enum BillStatus {

    DRAFT(0),
    ISSUED(1),
    PAID(2),
    OVERDUE(3),
    CANCELED(4),
    REFUNDED(5),
    PARTIALLY_PAID(6);

    private final Integer value;

    BillStatus(Integer value) {
        this.value = value;
    }

    public Integer getValue() {
        return value;
    }

    public boolean isPayable() {
        return this == DRAFT || this == ISSUED || this == OVERDUE;
    }

    public boolean isTerminal() {
        return this == PAID || this == CANCELED || this == REFUNDED;
    }
}
