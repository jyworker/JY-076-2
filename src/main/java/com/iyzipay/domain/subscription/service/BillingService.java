package com.iyzipay.domain.subscription.service;

import com.iyzipay.domain.subscription.model.aggregate.SubscriptionAggregate;
import com.iyzipay.domain.subscription.model.entity.Bill;
import com.iyzipay.domain.subscription.model.entity.BillItem;
import com.iyzipay.domain.subscription.model.entity.PlanVersion;
import com.iyzipay.domain.subscription.model.enums.BillStatus;
import com.iyzipay.domain.subscription.model.enums.LedgerEntryType;
import com.iyzipay.domain.subscription.model.vo.BillingCycle;
import com.iyzipay.domain.subscription.model.vo.Money;
import com.iyzipay.domain.subscription.repository.BillRepository;
import com.iyzipay.domain.subscription.repository.SubscriptionRepository;
import com.iyzipay.model.subscription.enumtype.SubscriptionStatus;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.UUID;

public class BillingService {

    private final SubscriptionRepository subscriptionRepository;
    private final BillRepository billRepository;
    private final PlanVersioningService planVersioningService;

    public BillingService(SubscriptionRepository subscriptionRepository,
                         BillRepository billRepository,
                         PlanVersioningService planVersioningService) {
        this.subscriptionRepository = subscriptionRepository;
        this.billRepository = billRepository;
        this.planVersioningService = planVersioningService;
    }

    public Bill generateBill(String subscriptionReferenceCode, ZonedDateTime now) {
        SubscriptionAggregate subscription = getSubscription(subscriptionReferenceCode);

        if (subscription.getStatus() != SubscriptionStatus.ACTIVE) {
            throw new IllegalStateException("Cannot generate bill for non-active subscription");
        }

        Bill bill = subscription.generateNextBill(now);
        subscriptionRepository.save(subscription);
        return billRepository.save(bill);
    }

    public Bill recalculateBill(String billId) {
        Bill bill = getBill(billId);

        if (bill.getStatus().isTerminal()) {
            throw new IllegalStateException("Cannot recalculate terminal bill: " + bill.getStatus());
        }

        bill.recalculate();
        return billRepository.save(bill);
    }

    public Bill recalculateBillWithProration(String billId,
                                             String newPlanVersionId,
                                             ZonedDateTime changeEffectiveTime) {
        Bill bill = getBill(billId);

        if (bill.getStatus().isTerminal()) {
            throw new IllegalStateException("Cannot recalculate terminal bill: " + bill.getStatus());
        }

        PlanVersion newPlanVersion = planVersioningService.getVersionById(newPlanVersionId);
        BillingCycle cycle = bill.getBillingCycle();

        if (!changeEffectiveTime.isAfter(cycle.getStartDate())
                || !changeEffectiveTime.isBefore(cycle.getEndDate())) {
            throw new IllegalArgumentException(
                    "Change effective time must be within billing cycle");
        }

        long totalSeconds = cycle.getDurationSeconds();
        long oldPlanSeconds = java.time.Duration.between(
                cycle.getStartDate(), changeEffectiveTime).getSeconds();
        long newPlanSeconds = totalSeconds - oldPlanSeconds;

        Money oldPlanPrice = getOriginalPlanPrice(bill);
        Money newPlanPrice = newPlanVersion.getPrice();

        Money oldPlanAmount = oldPlanPrice.prorate(oldPlanSeconds, totalSeconds);
        Money newPlanAmount = newPlanPrice.prorate(newPlanSeconds, totalSeconds);
        Money newTotal = oldPlanAmount.add(newPlanAmount);

        BillItem oldPlanItem = BillItem.builder()
                .itemId(UUID.randomUUID().toString())
                .description("Old plan proration")
                .amount(oldPlanAmount)
                .quantity(1)
                .type(LedgerEntryType.PRORATION_CHARGE)
                .build();

        BillItem newPlanItem = BillItem.builder()
                .itemId(UUID.randomUUID().toString())
                .description("New plan proration")
                .amount(newPlanAmount)
                .quantity(1)
                .type(LedgerEntryType.PRORATION_CHARGE)
                .build();

        List<BillItem> newItems = new ArrayList<>();
        newItems.add(oldPlanItem);
        newItems.add(newPlanItem);
        bill.replaceItems(newItems);

        return billRepository.save(bill);
    }

    public Bill issueBill(String billId) {
        Bill bill = getBill(billId);
        bill.issue();
        return billRepository.save(bill);
    }

    public Bill cancelBill(String billId) {
        Bill bill = getBill(billId);
        bill.cancel();
        return billRepository.save(bill);
    }

    public void markOverdueBills(ZonedDateTime now) {
        List<Bill> overdueBills = billRepository.findOverdueBills();
        for (Bill bill : overdueBills) {
            if (bill.getStatus() == BillStatus.ISSUED && bill.isOverdue(now)) {
                bill.markOverdue();
                billRepository.save(bill);
            }
        }
    }

    public Bill getBill(String billId) {
        return billRepository.findByBillId(billId)
                .orElseThrow(() -> new IllegalArgumentException("Bill not found: " + billId));
    }

    public List<Bill> getSubscriptionBills(String subscriptionReferenceCode) {
        return billRepository.findBySubscriptionReferenceCode(subscriptionReferenceCode);
    }

    public Money calculateProratedAmount(Money fullAmount,
                                          ZonedDateTime cycleStart,
                                          ZonedDateTime cycleEnd,
                                          ZonedDateTime effectiveFrom) {
        if (!effectiveFrom.isAfter(cycleStart) || !effectiveFrom.isBefore(cycleEnd)) {
            return fullAmount;
        }

        long totalSeconds = java.time.Duration.between(cycleStart, cycleEnd).getSeconds();
        long remainingSeconds = java.time.Duration.between(effectiveFrom, cycleEnd).getSeconds();

        return fullAmount.prorate(remainingSeconds, totalSeconds);
    }

    private Money getOriginalPlanPrice(Bill bill) {
        if (bill.getItems().isEmpty()) {
            return bill.getTotalAmount();
        }
        return bill.getItems().get(0).getAmount();
    }

    private SubscriptionAggregate getSubscription(String referenceCode) {
        return subscriptionRepository.findByReferenceCode(referenceCode)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Subscription not found: " + referenceCode));
    }
}
