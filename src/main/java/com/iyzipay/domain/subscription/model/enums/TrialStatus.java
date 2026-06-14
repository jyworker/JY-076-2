package com.iyzipay.domain.subscription.model.enums;

public enum TrialStatus {

    NOT_ELIGIBLE(0),
    NOT_STARTED(1),
    IN_TRIAL(2),
    TRIAL_ENDED(3),
    CONVERTED(4),
    CANCELLED(5);

    private final Integer value;

    TrialStatus(Integer value) {
        this.value = value;
    }

    public Integer getValue() {
        return value;
    }

    public boolean canConvertToPaid() {
        return this == IN_TRIAL || this == TRIAL_ENDED;
    }
}
