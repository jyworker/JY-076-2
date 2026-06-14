package com.iyzipay.domain.subscription.model.aggregate;

import com.iyzipay.domain.subscription.model.entity.Bill;
import com.iyzipay.domain.subscription.model.entity.BillItem;
import com.iyzipay.domain.subscription.model.entity.LedgerEntry;
import com.iyzipay.domain.subscription.model.entity.PaymentAttempt;
import com.iyzipay.domain.subscription.model.entity.PlanVersion;
import com.iyzipay.domain.subscription.model.enums.BillStatus;
import com.iyzipay.domain.subscription.model.enums.LedgerEntryType;
import com.iyzipay.domain.subscription.model.enums.SubscriptionPhase;
import com.iyzipay.domain.subscription.model.enums.TrialStatus;
import com.iyzipay.domain.subscription.model.vo.BillingCycle;
import com.iyzipay.domain.subscription.model.vo.Money;
import com.iyzipay.domain.subscription.model.vo.TrialPeriod;
import com.iyzipay.model.subscription.enumtype.SubscriptionStatus;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public class SubscriptionAggregate {

    private final String referenceCode;
    private final String customerReferenceCode;
    private String currentPlanVersionId;
    private PlanVersion currentPlanVersion;
    private SubscriptionStatus status;
    private SubscriptionPhase phase;
    private TrialPeriod trialPeriod;
    private TrialStatus trialStatus;
    private ZonedDateTime startDate;
    private ZonedDateTime currentPeriodStart;
    private ZonedDateTime currentPeriodEnd;
    private ZonedDateTime canceledAt;
    private int currentCycleNumber;
    private final String currencyCode;
    private final List<Bill> bills;
    private final List<LedgerEntry> ledgerEntries;
    private final List<PlanVersion> planVersionHistory;
    private ZonedDateTime createdAt;
    private ZonedDateTime updatedAt;
    private long version;

    private SubscriptionAggregate(Builder builder) {
        this.referenceCode = builder.referenceCode;
        this.customerReferenceCode = builder.customerReferenceCode;
        this.currentPlanVersionId = builder.currentPlanVersionId;
        this.currentPlanVersion = builder.currentPlanVersion;
        this.status = builder.status;
        this.phase = builder.phase;
        this.trialPeriod = builder.trialPeriod;
        this.trialStatus = builder.trialStatus;
        this.startDate = builder.startDate;
        this.currentPeriodStart = builder.currentPeriodStart;
        this.currentPeriodEnd = builder.currentPeriodEnd;
        this.canceledAt = builder.canceledAt;
        this.currentCycleNumber = builder.currentCycleNumber;
        this.currencyCode = builder.currencyCode;
        this.bills = new ArrayList<>(builder.bills);
        this.ledgerEntries = new ArrayList<>(builder.ledgerEntries);
        this.planVersionHistory = new ArrayList<>(builder.planVersionHistory);
        this.createdAt = builder.createdAt;
        this.updatedAt = builder.updatedAt;
        this.version = builder.version;
    }

    public void activateTrial(ZonedDateTime now) {
        if (status != SubscriptionStatus.ACTIVE && status != SubscriptionStatus.PENDING) {
            throw new IllegalStateException("Cannot activate trial from status: " + status);
        }
        if (!currentPlanVersion.hasTrial()) {
            throw new IllegalStateException("Current plan does not have a trial period");
        }
        this.trialPeriod = TrialPeriod.create(currentPlanVersion.getTrialPeriodDays(), now);
        this.trialStatus = TrialStatus.IN_TRIAL;
        this.phase = SubscriptionPhase.TRIAL;
        this.status = SubscriptionStatus.ACTIVE;
        this.startDate = now;
        this.currentPeriodStart = now;
        this.currentPeriodEnd = trialPeriod.getTrialEndDate();
        this.updatedAt = now;
        this.version++;
    }

    public void activatePaid(ZonedDateTime now) {
        if (status != SubscriptionStatus.ACTIVE && status != SubscriptionStatus.PENDING) {
            throw new IllegalStateException("Cannot activate paid subscription from status: " + status);
        }
        this.trialStatus = TrialStatus.NOT_ELIGIBLE;
        this.trialPeriod = TrialPeriod.empty();
        this.phase = SubscriptionPhase.STANDARD;
        this.status = SubscriptionStatus.ACTIVE;
        this.startDate = now;

        ZonedDateTime cycleStart = now;
        ZonedDateTime cycleEnd = calculateNextBillingDate(cycleStart);
        this.currentPeriodStart = cycleStart;
        this.currentPeriodEnd = cycleEnd;
        this.currentCycleNumber = 1;

        Bill bill = generateBillForCycle(cycleStart, cycleEnd, 1);
        bills.add(bill);

        addLedgerEntry(LedgerEntryType.CHARGE, bill.getTotalAmount(), bill.getBillId(), now, "Subscription activation");

        this.updatedAt = now;
        this.version++;
    }

    public void convertFromTrialToPaid(ZonedDateTime now) {
        if (trialStatus != TrialStatus.IN_TRIAL && trialStatus != TrialStatus.TRIAL_ENDED) {
            throw new IllegalStateException("Cannot convert from trial status: " + trialStatus);
        }
        this.trialStatus = TrialStatus.CONVERTED;
        this.phase = SubscriptionPhase.STANDARD;
        this.trialPeriod = trialPeriod.markUsed();

        ZonedDateTime cycleStart = now;
        ZonedDateTime cycleEnd = calculateNextBillingDate(cycleStart);
        this.currentPeriodStart = cycleStart;
        this.currentPeriodEnd = cycleEnd;
        this.currentCycleNumber = 1;

        Bill bill = generateBillForCycle(cycleStart, cycleEnd, 1);
        bills.add(bill);

        addLedgerEntry(LedgerEntryType.CHARGE, bill.getTotalAmount(), bill.getBillId(), now, "Trial conversion to paid");

        this.updatedAt = now;
        this.version++;
    }

    public void endTrial(ZonedDateTime now) {
        if (trialStatus != TrialStatus.IN_TRIAL) {
            throw new IllegalStateException("Cannot end trial from status: " + trialStatus);
        }
        this.trialStatus = TrialStatus.TRIAL_ENDED;
        this.updatedAt = now;
        this.version++;
    }

    public void upgradePlan(PlanVersion newPlanVersion, ZonedDateTime now) {
        if (status != SubscriptionStatus.ACTIVE) {
            throw new IllegalStateException("Cannot upgrade non-active subscription");
        }
        if (newPlanVersion.getPrice().compareTo(currentPlanVersion.getPrice()) <= 0) {
            throw new IllegalArgumentException("New plan must be more expensive for upgrade");
        }

        BillItem prorationResult = calculateProration(newPlanVersion, now);

        if (!planVersionHistory.contains(currentPlanVersion)) {
            planVersionHistory.add(currentPlanVersion);
        }

        this.currentPlanVersion = newPlanVersion;
        this.currentPlanVersionId = newPlanVersion.getVersionId();

        ZonedDateTime newCycleEnd = calculateNextBillingDate(now);
        this.currentPeriodStart = now;
        this.currentPeriodEnd = newCycleEnd;

        Bill newBill = generateBillForCycle(now, newCycleEnd, currentCycleNumber + 1);
        if (prorationResult != null && prorationResult.getAmount().isPositive()) {
            newBill.addItem(prorationResult);
        }
        bills.add(newBill);

        addLedgerEntry(LedgerEntryType.PRORATION_CHARGE,
                prorationResult != null ? prorationResult.getAmount() : Money.zero(currencyCode),
                newBill.getBillId(), now, "Plan upgrade proration");

        this.updatedAt = now;
        this.version++;
    }

    public void downgradePlan(PlanVersion newPlanVersion, ZonedDateTime now) {
        if (status != SubscriptionStatus.ACTIVE) {
            throw new IllegalStateException("Cannot downgrade non-active subscription");
        }
        if (newPlanVersion.getPrice().compareTo(currentPlanVersion.getPrice()) >= 0) {
            throw new IllegalArgumentException("New plan must be cheaper for downgrade");
        }

        if (!planVersionHistory.contains(currentPlanVersion)) {
            planVersionHistory.add(currentPlanVersion);
        }

        this.currentPlanVersion = newPlanVersion;
        this.currentPlanVersionId = newPlanVersion.getVersionId();
        this.status = SubscriptionStatus.UPGRADED;

        addLedgerEntry(LedgerEntryType.PRORATION_CREDIT,
                calculateProrationCredit(newPlanVersion, now),
                null, now, "Plan downgrade credit");

        this.updatedAt = now;
        this.version++;
    }

    public Bill generateNextBill(ZonedDateTime now) {
        if (status != SubscriptionStatus.ACTIVE) {
            throw new IllegalStateException("Cannot generate bill for non-active subscription");
        }

        ZonedDateTime nextStart = currentPeriodEnd;
        ZonedDateTime nextEnd = calculateNextBillingDate(nextStart);
        int nextCycle = currentCycleNumber + 1;

        Bill bill = generateBillForCycle(nextStart, nextEnd, nextCycle);
        bills.add(bill);

        this.currentPeriodStart = nextStart;
        this.currentPeriodEnd = nextEnd;
        this.currentCycleNumber = nextCycle;
        this.updatedAt = now;
        this.version++;

        return bill;
    }

    public void cancel(ZonedDateTime now) {
        if (status == SubscriptionStatus.CANCELED || status == SubscriptionStatus.EXPIRED) {
            throw new IllegalStateException("Subscription already canceled or expired");
        }
        this.status = SubscriptionStatus.CANCELED;
        this.canceledAt = now;
        this.updatedAt = now;
        this.version++;
    }

    public void retryPayment(String billId, ZonedDateTime now) {
        Bill bill = findBillById(billId);
        if (bill == null) {
            throw new IllegalArgumentException("Bill not found: " + billId);
        }
        if (!bill.canRetryPayment()) {
            throw new IllegalStateException("Bill cannot be retried");
        }

        int attemptNumber = bill.getFailedPaymentAttempts() + 1;
        PaymentAttempt attempt = PaymentAttempt.builder()
                .attemptId(UUID.randomUUID().toString())
                .billId(billId)
                .subscriptionReferenceCode(referenceCode)
                .amount(bill.getOutstandingAmount())
                .attemptNumber(attemptNumber)
                .idempotencyKey(generateIdempotencyKey(billId, attemptNumber))
                .attemptedAt(now)
                .build();

        bill.addPaymentAttempt(attempt);
        this.updatedAt = now;
        this.version++;
    }

    public void recordPaymentSuccess(String billId, String externalPaymentId, Money amount, ZonedDateTime now) {
        Bill bill = findBillById(billId);
        if (bill == null) {
            throw new IllegalArgumentException("Bill not found: " + billId);
        }

        PaymentAttempt lastAttempt = findLatestPaymentAttempt(bill);
        if (lastAttempt != null) {
            lastAttempt.markSuccess(externalPaymentId);
        }

        bill.markPaid(amount);

        addLedgerEntry(LedgerEntryType.CHARGE, amount, billId, now, "Payment received");

        this.updatedAt = now;
        this.version++;
    }

    public void recordPaymentFailure(String billId, String failureCode, String failureReason, ZonedDateTime now) {
        Bill bill = findBillById(billId);
        if (bill == null) {
            throw new IllegalArgumentException("Bill not found: " + billId);
        }

        PaymentAttempt lastAttempt = findLatestPaymentAttempt(bill);
        if (lastAttempt != null) {
            lastAttempt.markFailed(failureCode, failureReason);
        }

        if (bill.getStatus() == BillStatus.ISSUED && bill.getFailedPaymentAttempts() >= 3) {
            bill.markOverdue();
        }

        this.updatedAt = now;
        this.version++;
    }

    public void recalculateBill(String billId) {
        Bill billObj = findBillById(billId);
        if (billObj == null) {
            throw new IllegalArgumentException("Bill not found: " + billId);
        }
        billObj.recalculate();
        this.version++;
        this.updatedAt = ZonedDateTime.now();
    }

    private Bill generateBillForCycle(ZonedDateTime cycleStart, ZonedDateTime cycleEnd, int cycleNumber) {
        BillingCycle billingCycle = BillingCycle.of(cycleStart, cycleEnd, cycleNumber);
        Money price = currentPlanVersion.getPrice();

        BillItem item = BillItem.builder()
                .itemId(UUID.randomUUID().toString())
                .description(currentPlanVersion.getName() + " - Cycle " + cycleNumber)
                .amount(price)
                .quantity(1)
                .type(LedgerEntryType.CHARGE)
                .build();

        return Bill.builder()
                .billId(generateBillId(cycleNumber))
                .subscriptionReferenceCode(referenceCode)
                .planVersionId(currentPlanVersionId)
                .billingCycle(billingCycle)
                .totalAmount(price)
                .paidAmount(Money.zero(currencyCode))
                .status(BillStatus.DRAFT)
                .currencyCode(currencyCode)
                .dueDate(cycleStart)
                .items(Collections.singletonList(item))
                .createdAt(ZonedDateTime.now())
                .build();
    }

    private BillItem calculateProration(PlanVersion newPlanVersion, ZonedDateTime now) {
        long remainingSeconds = java.time.Duration.between(now, currentPeriodEnd).getSeconds();
        long totalSeconds = java.time.Duration.between(currentPeriodStart, currentPeriodEnd).getSeconds();

        if (totalSeconds <= 0 || remainingSeconds <= 0) {
            return null;
        }

        Money priceDiff = newPlanVersion.getPrice().subtract(currentPlanVersion.getPrice());

        if (priceDiff.isPositive()) {
            Money proratedCharge = priceDiff.prorate(remainingSeconds, totalSeconds);
            return BillItem.builder()
                    .itemId(UUID.randomUUID().toString())
                    .description("Proration charge for plan upgrade")
                    .amount(proratedCharge)
                    .quantity(1)
                    .type(LedgerEntryType.PRORATION_CHARGE)
                    .build();
        }
        return null;
    }

    private Money calculateProrationCredit(PlanVersion newPlanVersion, ZonedDateTime now) {
        long remainingSeconds = java.time.Duration.between(now, currentPeriodEnd).getSeconds();
        long totalSeconds = java.time.Duration.between(currentPeriodStart, currentPeriodEnd).getSeconds();

        if (totalSeconds <= 0 || remainingSeconds <= 0) {
            return Money.zero(currencyCode);
        }

        Money priceDiff = currentPlanVersion.getPrice().subtract(newPlanVersion.getPrice());
        return priceDiff.prorate(remainingSeconds, totalSeconds);
    }

    private ZonedDateTime calculateNextBillingDate(ZonedDateTime from) {
        switch (currentPlanVersion.getPaymentInterval()) {
            case DAILY:
                return from.plusDays(currentPlanVersion.getPaymentIntervalCount());
            case WEEKLY:
                return from.plusWeeks(currentPlanVersion.getPaymentIntervalCount());
            case MONTHLY:
                return from.plusMonths(currentPlanVersion.getPaymentIntervalCount());
            case YEARLY:
                return from.plusYears(currentPlanVersion.getPaymentIntervalCount());
            default:
                throw new IllegalStateException("Unknown payment interval");
        }
    }

    private Bill findBillById(String billId) {
        for (Bill bill : bills) {
            if (bill.getBillId().equals(billId)) {
                return bill;
            }
        }
        return null;
    }

    private PaymentAttempt findLatestPaymentAttempt(Bill bill) {
        List<PaymentAttempt> attempts = bill.getPaymentAttempts();
        if (attempts.isEmpty()) {
            return null;
        }
        return attempts.get(attempts.size() - 1);
    }

    private void addLedgerEntry(LedgerEntryType type, Money amount, String billId,
                               ZonedDateTime effectiveTime, String description) {
        LedgerEntry entry = LedgerEntry.builder()
                .entryId(UUID.randomUUID().toString())
                .subscriptionReferenceCode(referenceCode)
                .billId(billId)
                .type(type)
                .amount(amount)
                .entryTime(ZonedDateTime.now())
                .effectiveTime(effectiveTime)
                .entryZone(effectiveTime.getZone())
                .description(description)
                .referenceId(referenceCode)
                .version(String.valueOf(version))
                .build();
        ledgerEntries.add(entry);
    }

    private String generateBillId(int cycleNumber) {
        return "BILL-" + referenceCode + "-" + cycleNumber;
    }

    private String generateIdempotencyKey(String billId, int attemptNumber) {
        return billId + "-" + attemptNumber + "-" + version;
    }

    public boolean isInTrial(ZonedDateTime now) {
        if (trialStatus != TrialStatus.IN_TRIAL) {
            return false;
        }
        return trialPeriod != null && trialPeriod.isActive(now);
    }

    public boolean isTrialEnded(ZonedDateTime now) {
        return trialPeriod != null && trialPeriod.hasEnded(now);
    }

    public Money getCurrentBalance() {
        Money balance = Money.zero(currencyCode);
        for (LedgerEntry entry : ledgerEntries) {
            if (entry.getType() == LedgerEntryType.CHARGE
                    || entry.getType() == LedgerEntryType.PRORATION_CHARGE
                    || entry.getType() == LedgerEntryType.DEBIT) {
                balance = balance.add(entry.getAmount());
            } else if (entry.getType() == LedgerEntryType.CREDIT
                    || entry.getType() == LedgerEntryType.REFUND
                    || entry.getType() == LedgerEntryType.PRORATION_CREDIT
                    || entry.getType() == LedgerEntryType.TRIAL_CREDIT) {
                balance = balance.subtract(entry.getAmount());
            }
        }
        return balance;
    }

    public String getReferenceCode() {
        return referenceCode;
    }

    public String getCustomerReferenceCode() {
        return customerReferenceCode;
    }

    public String getCurrentPlanVersionId() {
        return currentPlanVersionId;
    }

    public PlanVersion getCurrentPlanVersion() {
        return currentPlanVersion;
    }

    public SubscriptionStatus getStatus() {
        return status;
    }

    public SubscriptionPhase getPhase() {
        return phase;
    }

    public TrialPeriod getTrialPeriod() {
        return trialPeriod;
    }

    public TrialStatus getTrialStatus() {
        return trialStatus;
    }

    public ZonedDateTime getStartDate() {
        return startDate;
    }

    public ZonedDateTime getCurrentPeriodStart() {
        return currentPeriodStart;
    }

    public ZonedDateTime getCurrentPeriodEnd() {
        return currentPeriodEnd;
    }

    public ZonedDateTime getCanceledAt() {
        return canceledAt;
    }

    public int getCurrentCycleNumber() {
        return currentCycleNumber;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public List<Bill> getBills() {
        return Collections.unmodifiableList(bills);
    }

    public List<LedgerEntry> getLedgerEntries() {
        return Collections.unmodifiableList(ledgerEntries);
    }

    public List<PlanVersion> getPlanVersionHistory() {
        return Collections.unmodifiableList(planVersionHistory);
    }

    public ZonedDateTime getCreatedAt() {
        return createdAt;
    }

    public ZonedDateTime getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private String referenceCode;
        private String customerReferenceCode;
        private String currentPlanVersionId;
        private PlanVersion currentPlanVersion;
        private SubscriptionStatus status = SubscriptionStatus.PENDING;
        private SubscriptionPhase phase = SubscriptionPhase.STANDARD;
        private TrialPeriod trialPeriod = TrialPeriod.empty();
        private TrialStatus trialStatus = TrialStatus.NOT_ELIGIBLE;
        private ZonedDateTime startDate;
        private ZonedDateTime currentPeriodStart;
        private ZonedDateTime currentPeriodEnd;
        private ZonedDateTime canceledAt;
        private int currentCycleNumber = 0;
        private String currencyCode;
        private List<Bill> bills = new ArrayList<>();
        private List<LedgerEntry> ledgerEntries = new ArrayList<>();
        private List<PlanVersion> planVersionHistory = new ArrayList<>();
        private ZonedDateTime createdAt;
        private ZonedDateTime updatedAt;
        private long version = 0;

        public Builder referenceCode(String referenceCode) {
            this.referenceCode = referenceCode;
            return this;
        }

        public Builder customerReferenceCode(String customerReferenceCode) {
            this.customerReferenceCode = customerReferenceCode;
            return this;
        }

        public Builder currentPlanVersionId(String currentPlanVersionId) {
            this.currentPlanVersionId = currentPlanVersionId;
            return this;
        }

        public Builder currentPlanVersion(PlanVersion currentPlanVersion) {
            this.currentPlanVersion = currentPlanVersion;
            return this;
        }

        public Builder status(SubscriptionStatus status) {
            this.status = status;
            return this;
        }

        public Builder phase(SubscriptionPhase phase) {
            this.phase = phase;
            return this;
        }

        public Builder trialPeriod(TrialPeriod trialPeriod) {
            this.trialPeriod = trialPeriod;
            return this;
        }

        public Builder trialStatus(TrialStatus trialStatus) {
            this.trialStatus = trialStatus;
            return this;
        }

        public Builder startDate(ZonedDateTime startDate) {
            this.startDate = startDate;
            return this;
        }

        public Builder currentPeriodStart(ZonedDateTime currentPeriodStart) {
            this.currentPeriodStart = currentPeriodStart;
            return this;
        }

        public Builder currentPeriodEnd(ZonedDateTime currentPeriodEnd) {
            this.currentPeriodEnd = currentPeriodEnd;
            return this;
        }

        public Builder canceledAt(ZonedDateTime canceledAt) {
            this.canceledAt = canceledAt;
            return this;
        }

        public Builder currentCycleNumber(int currentCycleNumber) {
            this.currentCycleNumber = currentCycleNumber;
            return this;
        }

        public Builder currencyCode(String currencyCode) {
            this.currencyCode = currencyCode;
            return this;
        }

        public Builder bills(List<Bill> bills) {
            this.bills = bills;
            return this;
        }

        public Builder ledgerEntries(List<LedgerEntry> ledgerEntries) {
            this.ledgerEntries = ledgerEntries;
            return this;
        }

        public Builder planVersionHistory(List<PlanVersion> planVersionHistory) {
            this.planVersionHistory = planVersionHistory;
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

        public Builder version(long version) {
            this.version = version;
            return this;
        }

        public SubscriptionAggregate build() {
            if (referenceCode == null || referenceCode.isEmpty()) {
                throw new IllegalArgumentException("referenceCode must not be empty");
            }
            if (currentPlanVersion == null) {
                throw new IllegalArgumentException("currentPlanVersion must not be null");
            }
            if (currencyCode == null) {
                currencyCode = currentPlanVersion.getPrice().getCurrencyCode();
            }
            if (createdAt == null) {
                createdAt = ZonedDateTime.now();
            }
            if (updatedAt == null) {
                updatedAt = createdAt;
            }
            return new SubscriptionAggregate(this);
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        SubscriptionAggregate that = (SubscriptionAggregate) o;
        return referenceCode.equals(that.referenceCode);
    }

    @Override
    public int hashCode() {
        return Objects.hash(referenceCode);
    }
}
