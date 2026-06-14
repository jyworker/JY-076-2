package com.iyzipay.domain.subscription.model.vo;

import java.time.ZonedDateTime;
import java.util.Objects;

public class BillingCycle {

    private final ZonedDateTime startDate;
    private final ZonedDateTime endDate;
    private final int cycleNumber;

    private BillingCycle(ZonedDateTime startDate, ZonedDateTime endDate, int cycleNumber) {
        if (startDate == null) {
            throw new IllegalArgumentException("startDate must not be null");
        }
        if (endDate == null) {
            throw new IllegalArgumentException("endDate must not be null");
        }
        if (!endDate.isAfter(startDate)) {
            throw new IllegalArgumentException("endDate must be after startDate");
        }
        this.startDate = startDate;
        this.endDate = endDate;
        this.cycleNumber = cycleNumber;
    }

    public static BillingCycle of(ZonedDateTime startDate, ZonedDateTime endDate, int cycleNumber) {
        return new BillingCycle(startDate, endDate, cycleNumber);
    }

    public boolean contains(ZonedDateTime dateTime) {
        return !dateTime.isBefore(startDate) && dateTime.isBefore(endDate);
    }

    public long getDurationDays() {
        return java.time.Duration.between(startDate, endDate).toDays();
    }

    public long getDurationSeconds() {
        return java.time.Duration.between(startDate, endDate).getSeconds();
    }

    public ZonedDateTime getStartDate() {
        return startDate;
    }

    public ZonedDateTime getEndDate() {
        return endDate;
    }

    public int getCycleNumber() {
        return cycleNumber;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        BillingCycle that = (BillingCycle) o;
        return cycleNumber == that.cycleNumber && startDate.equals(that.startDate) && endDate.equals(that.endDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(startDate, endDate, cycleNumber);
    }
}
