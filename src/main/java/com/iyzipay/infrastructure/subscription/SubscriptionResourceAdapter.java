package com.iyzipay.infrastructure.subscription;

import com.iyzipay.Options;
import com.iyzipay.domain.subscription.model.aggregate.SubscriptionAggregate;
import com.iyzipay.domain.subscription.model.entity.Bill;
import com.iyzipay.domain.subscription.model.entity.PlanVersion;
import com.iyzipay.domain.subscription.model.enums.BillStatus;
import com.iyzipay.domain.subscription.model.enums.SubscriptionPhase;
import com.iyzipay.domain.subscription.model.enums.TrialStatus;
import com.iyzipay.domain.subscription.model.vo.BillingCycle;
import com.iyzipay.domain.subscription.model.vo.Money;
import com.iyzipay.domain.subscription.model.vo.TrialPeriod;
import com.iyzipay.domain.subscription.repository.SubscriptionRepository;
import com.iyzipay.model.subscription.Subscription;
import com.iyzipay.model.subscription.enumtype.SubscriptionOrderStatus;
import com.iyzipay.model.subscription.enumtype.SubscriptionStatus;
import com.iyzipay.model.subscription.resource.SubscriptionData;
import com.iyzipay.model.subscription.resource.SubscriptionOrderData;

import java.math.BigDecimal;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class SubscriptionResourceAdapter implements SubscriptionRepository {

    private final Options options;
    private final PlanVersionResourceAdapter planVersionAdapter;
    private final Map<String, SubscriptionAggregate> cache;

    public SubscriptionResourceAdapter(Options options,
                                       PlanVersionResourceAdapter planVersionAdapter) {
        this.options = options;
        this.planVersionAdapter = planVersionAdapter;
        this.cache = new ConcurrentHashMap<>();
    }

    @Override
    public Optional<SubscriptionAggregate> findByReferenceCode(String referenceCode) {
        if (cache.containsKey(referenceCode)) {
            return Optional.of(cache.get(referenceCode));
        }

        try {
            Subscription resource = Subscription.retrieve(referenceCode, options);
            if (resource != null && resource.getSubscriptionData() != null) {
                SubscriptionAggregate domain = convertToDomain(resource.getSubscriptionData());
                cache.put(referenceCode, domain);
                return Optional.of(domain);
            }
        } catch (Exception e) {
        }

        return Optional.empty();
    }

    @Override
    public SubscriptionAggregate save(SubscriptionAggregate subscription) {
        cache.put(subscription.getReferenceCode(), subscription);
        return subscription;
    }

    @Override
    public boolean existsByReferenceCode(String referenceCode) {
        if (cache.containsKey(referenceCode)) {
            return true;
        }

        try {
            Subscription resource = Subscription.retrieve(referenceCode, options);
            return resource != null && resource.getSubscriptionData() != null;
        } catch (Exception e) {
            return false;
        }
    }

    private SubscriptionAggregate convertToDomain(SubscriptionData data) {
        PlanVersion planVersion = loadPlanVersion(data.getPricingPlanReferenceCode());

        SubscriptionStatus status = convertStatus(data.getSubscriptionStatus());
        ZonedDateTime startDate = parseDate(data.getStartDate());
        ZonedDateTime endDate = parseDate(data.getEndDate());
        ZonedDateTime trialStart = parseDate(data.getTrialStartDate());
        ZonedDateTime trialEnd = parseDate(data.getTrialEndDate());
        ZonedDateTime createdAt = parseDate(data.getCreatedDate());
        ZonedDateTime canceledAt = data.getCanceledAt() != null
                ? parseDate(data.getCanceledAt()) : null;

        TrialPeriod trialPeriod = buildTrialPeriod(data, trialStart, trialEnd);
        TrialStatus trialStatus = determineTrialStatus(data, trialPeriod);
        SubscriptionPhase phase = determinePhase(status, trialStatus);

        List<Bill> bills = convertBills(data, planVersion);

        return SubscriptionAggregate.builder()
                .referenceCode(data.getReferenceCode())
                .customerReferenceCode(data.getCustomerReferenceCode())
                .currentPlanVersionId(data.getPricingPlanReferenceCode())
                .currentPlanVersion(planVersion)
                .status(status)
                .phase(phase)
                .trialPeriod(trialPeriod)
                .trialStatus(trialStatus)
                .startDate(startDate)
                .currentPeriodStart(startDate)
                .currentPeriodEnd(endDate)
                .canceledAt(canceledAt)
                .currentCycleNumber(1)
                .currencyCode("TRY")
                .bills(bills)
                .createdAt(createdAt)
                .updatedAt(createdAt)
                .version(1)
                .build();
    }

    private PlanVersion loadPlanVersion(String planReferenceCode) {
        if (planReferenceCode == null) {
            return null;
        }
        return planVersionAdapter.findLatestByPlanReferenceCode(planReferenceCode).orElse(null);
    }

    private TrialPeriod buildTrialPeriod(SubscriptionData data,
                                          ZonedDateTime trialStart,
                                          ZonedDateTime trialEnd) {
        Integer trialDays = data.getTrialDays();
        if (trialDays == null || trialDays <= 0) {
            return TrialPeriod.empty();
        }

        if (trialStart != null && trialEnd != null) {
            return TrialPeriod.create(trialDays, trialStart);
        }

        return TrialPeriod.empty();
    }

    private TrialStatus determineTrialStatus(SubscriptionData data, TrialPeriod trialPeriod) {
        if (trialPeriod.isEmpty()) {
            return TrialStatus.NOT_ELIGIBLE;
        }

        SubscriptionStatus status = convertStatus(data.getSubscriptionStatus());
        if (status == SubscriptionStatus.CANCELED) {
            return TrialStatus.CANCELLED;
        }

        ZonedDateTime now = ZonedDateTime.now();
        if (trialPeriod.isActive(now)) {
            return TrialStatus.IN_TRIAL;
        } else if (trialPeriod.hasEnded(now)) {
            if (status == SubscriptionStatus.ACTIVE) {
                return TrialStatus.CONVERTED;
            }
            return TrialStatus.TRIAL_ENDED;
        } else {
            return TrialStatus.NOT_STARTED;
        }
    }

    private SubscriptionPhase determinePhase(SubscriptionStatus status, TrialStatus trialStatus) {
        if (status == SubscriptionStatus.CANCELED || status == SubscriptionStatus.EXPIRED) {
            return SubscriptionPhase.EXPIRED;
        }

        if (trialStatus == TrialStatus.IN_TRIAL || trialStatus == TrialStatus.NOT_STARTED) {
            return SubscriptionPhase.TRIAL;
        }

        return SubscriptionPhase.STANDARD;
    }

    private List<Bill> convertBills(SubscriptionData data, PlanVersion planVersion) {
        List<Bill> bills = new ArrayList<>();
        if (data.getSubscriptionOrders() == null || planVersion == null) {
            return bills;
        }

        int cycleNumber = 1;
        for (SubscriptionOrderData order : data.getSubscriptionOrders()) {
            Bill bill = convertBill(order, data.getReferenceCode(),
                    planVersion.getVersionId(), cycleNumber++, planVersion.getPrice().getCurrencyCode());
            bills.add(bill);
        }

        return bills;
    }

    private Bill convertBill(SubscriptionOrderData order,
                             String subscriptionCode,
                             String planVersionId,
                             int cycleNumber,
                             String currencyCode) {
        ZonedDateTime startPeriod = parseDate(order.getStartPeriod());
        ZonedDateTime endPeriod = parseDate(order.getEndPeriod());

        BillingCycle billingCycle = BillingCycle.of(startPeriod, endPeriod, cycleNumber);
        BillStatus status = convertOrderStatus(order.getOrderStatus());

        return Bill.builder()
                .billId(order.getReferenceCode())
                .subscriptionReferenceCode(subscriptionCode)
                .planVersionId(planVersionId)
                .billingCycle(billingCycle)
                .totalAmount(Money.of(order.getPrice() != null
                        ? order.getPrice() : BigDecimal.ZERO, currencyCode))
                .paidAmount(status == BillStatus.PAID
                        ? Money.of(order.getPrice() != null
                                ? order.getPrice() : BigDecimal.ZERO, currencyCode)
                        : Money.zero(currencyCode))
                .status(status)
                .currencyCode(currencyCode)
                .dueDate(startPeriod)
                .createdAt(startPeriod)
                .build();
    }

    private SubscriptionStatus convertStatus(String status) {
        if (status == null) {
            return SubscriptionStatus.PENDING;
        }
        try {
            return SubscriptionStatus.valueOf(status);
        } catch (Exception e) {
            return SubscriptionStatus.PENDING;
        }
    }

    private BillStatus convertOrderStatus(SubscriptionOrderStatus orderStatus) {
        if (orderStatus == null) {
            return BillStatus.DRAFT;
        }
        switch (orderStatus) {
            case SUCCESS:
                return BillStatus.PAID;
            case FAILED:
                return BillStatus.OVERDUE;
            case WAITING:
            case PROCESSING:
            case QUEUED:
                return BillStatus.ISSUED;
            case SUBSCRIPTION_UPGRADED:
                return BillStatus.PAID;
            case SUBSCRIPTION_CANCELED:
                return BillStatus.CANCELED;
            default:
                return BillStatus.DRAFT;
        }
    }

    private ZonedDateTime parseDate(String dateStr) {
        if (dateStr == null || dateStr.isEmpty()) {
            return ZonedDateTime.now();
        }
        try {
            return ZonedDateTime.parse(dateStr);
        } catch (Exception e) {
            try {
                return ZonedDateTime.parse(dateStr, DateTimeFormatter.ISO_DATE_TIME);
            } catch (Exception e2) {
                return ZonedDateTime.now();
            }
        }
    }
}
