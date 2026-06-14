package com.iyzipay.domain.subscription.model.enums;

public enum SubscriptionPhase {

    TRIAL(1),
    INTRODUCTORY(2),
    STANDARD(3),
    PROMOTIONAL(4),
    EXPIRED(5);

    private final Integer value;

    SubscriptionPhase(Integer value) {
        this.value = value;
    }

    public Integer getValue() {
        return value;
    }
}
