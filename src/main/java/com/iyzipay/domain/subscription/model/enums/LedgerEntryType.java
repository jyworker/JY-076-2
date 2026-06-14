package com.iyzipay.domain.subscription.model.enums;

public enum LedgerEntryType {

    CHARGE("charge"),
    REFUND("refund"),
    CREDIT("credit"),
    DEBIT("debit"),
    PRORATION_CREDIT("proration_credit"),
    PRORATION_CHARGE("proration_charge"),
    TRIAL_CREDIT("trial_credit");

    private final String code;

    LedgerEntryType(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
