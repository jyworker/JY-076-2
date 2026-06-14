package com.iyzipay.domain.subscription.model.enums;

public enum PaymentStatus {

    PENDING(0),
    SUCCESS(1),
    FAILED(2),
    PROCESSING(3),
    CANCELED(4),
    REFUNDED(5);

    private final Integer value;

    PaymentStatus(Integer value) {
        this.value = value;
    }

    public Integer getValue() {
        return value;
    }

    public boolean isSuccess() {
        return this == SUCCESS || this == REFUNDED;
    }

    public boolean isFailure() {
        return this == FAILED || this == CANCELED;
    }
}
