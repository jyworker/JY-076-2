package com.iyzipay.domain.subscription.model.enums;

public enum PlanStatus {

    DRAFT(0),
    ACTIVE(1),
    INACTIVE(2),
    DEPRECATED(3);

    private final Integer value;

    PlanStatus(Integer value) {
        this.value = value;
    }

    public Integer getValue() {
        return value;
    }
}
