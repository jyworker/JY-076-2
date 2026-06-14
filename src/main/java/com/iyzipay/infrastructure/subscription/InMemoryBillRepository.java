package com.iyzipay.infrastructure.subscription;

import com.iyzipay.domain.subscription.model.entity.Bill;
import com.iyzipay.domain.subscription.model.enums.BillStatus;
import com.iyzipay.domain.subscription.repository.BillRepository;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryBillRepository implements BillRepository {

    private final Map<String, Bill> store;

    public InMemoryBillRepository() {
        this.store = new ConcurrentHashMap<>();
    }

    @Override
    public Optional<Bill> findByBillId(String billId) {
        return Optional.ofNullable(store.get(billId));
    }

    @Override
    public List<Bill> findBySubscriptionReferenceCode(String subscriptionReferenceCode) {
        List<Bill> result = new ArrayList<>();
        for (Bill bill : store.values()) {
            if (bill.getSubscriptionReferenceCode().equals(subscriptionReferenceCode)) {
                result.add(bill);
            }
        }
        return result;
    }

    @Override
    public List<Bill> findOverdueBills() {
        List<Bill> result = new ArrayList<>();
        ZonedDateTime now = ZonedDateTime.now();
        for (Bill bill : store.values()) {
            if (bill.isOverdue(now)) {
                result.add(bill);
            }
        }
        return result;
    }

    @Override
    public List<Bill> findBillsToRetry() {
        List<Bill> result = new ArrayList<>();
        for (Bill bill : store.values()) {
            if (bill.canRetryPayment()) {
                result.add(bill);
            }
        }
        return result;
    }

    @Override
    public Bill save(Bill bill) {
        store.put(bill.getBillId(), bill);
        return bill;
    }
}
