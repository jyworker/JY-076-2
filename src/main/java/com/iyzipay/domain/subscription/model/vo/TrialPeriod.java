package com.iyzipay.domain.subscription.model.vo;

import java.time.ZonedDateTime;
import java.util.Objects;

public class TrialPeriod {

    private final int trialDays;
    private final ZonedDateTime trialStartDate;
    private final ZonedDateTime trialEndDate;
    private final boolean trialUsed;

    private TrialPeriod(int trialDays, ZonedDateTime trialStartDate, ZonedDateTime trialEndDate, boolean trialUsed) {
        this.trialDays = trialDays;
        this.trialStartDate = trialStartDate;
        this.trialEndDate = trialEndDate;
        this.trialUsed = trialUsed;
    }

    public static TrialPeriod create(int trialDays, ZonedDateTime startDate) {
        if (trialDays <= 0) {
            throw new IllegalArgumentException("trialDays must be positive");
        }
        ZonedDateTime endDate = startDate.plusDays(trialDays);
        return new TrialPeriod(trialDays, startDate, endDate, false);
    }

    public static TrialPeriod empty() {
        return new TrialPeriod(0, null, null, false);
    }

    public boolean isActive(ZonedDateTime now) {
        if (trialStartDate == null || trialEndDate == null) {
            return false;
        }
        return !now.isBefore(trialStartDate) && now.isBefore(trialEndDate);
    }

    public boolean hasStarted(ZonedDateTime now) {
        return trialStartDate != null && !now.isBefore(trialStartDate);
    }

    public boolean hasEnded(ZonedDateTime now) {
        return trialEndDate != null && !now.isBefore(trialEndDate);
    }

    public long getRemainingDays(ZonedDateTime now) {
        if (!isActive(now)) {
            return 0;
        }
        return java.time.Duration.between(now, trialEndDate).toDays() + 1;
    }

    public TrialPeriod markUsed() {
        return new TrialPeriod(trialDays, trialStartDate, trialEndDate, true);
    }

    public boolean isEmpty() {
        return trialDays <= 0;
    }

    public int getTrialDays() {
        return trialDays;
    }

    public ZonedDateTime getTrialStartDate() {
        return trialStartDate;
    }

    public ZonedDateTime getTrialEndDate() {
        return trialEndDate;
    }

    public boolean isTrialUsed() {
        return trialUsed;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        TrialPeriod that = (TrialPeriod) o;
        return trialDays == that.trialDays && trialUsed == that.trialUsed
                && Objects.equals(trialStartDate, that.trialStartDate)
                && Objects.equals(trialEndDate, that.trialEndDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(trialDays, trialStartDate, trialEndDate, trialUsed);
    }
}
