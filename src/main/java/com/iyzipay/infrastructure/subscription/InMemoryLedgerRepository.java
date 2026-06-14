package com.iyzipay.infrastructure.subscription;

import com.iyzipay.domain.subscription.model.entity.LedgerEntry;
import com.iyzipay.domain.subscription.repository.LedgerRepository;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class InMemoryLedgerRepository implements LedgerRepository {

    private final Map<String, LedgerEntry> store;

    public InMemoryLedgerRepository() {
        this.store = new ConcurrentHashMap<>();
    }

    @Override
    public List<LedgerEntry> findBySubscriptionReferenceCode(String subscriptionReferenceCode) {
        List<LedgerEntry> result = new ArrayList<>();
        for (LedgerEntry entry : store.values()) {
            if (entry.getSubscriptionReferenceCode() != null
                    && entry.getSubscriptionReferenceCode().equals(subscriptionReferenceCode)) {
                result.add(entry);
            }
        }
        return result;
    }

    @Override
    public List<LedgerEntry> findByBillId(String billId) {
        List<LedgerEntry> result = new ArrayList<>();
        for (LedgerEntry entry : store.values()) {
            if (entry.getBillId() != null && entry.getBillId().equals(billId)) {
                result.add(entry);
            }
        }
        return result;
    }

    @Override
    public List<LedgerEntry> findByDateRange(ZonedDateTime start, ZonedDateTime end) {
        List<LedgerEntry> result = new ArrayList<>();
        for (LedgerEntry entry : store.values()) {
            ZonedDateTime entryTime = entry.getEntryTime();
            if (!entryTime.isBefore(start) && entryTime.isBefore(end)) {
                result.add(entry);
            }
        }
        return result;
    }

    @Override
    public LedgerEntry save(LedgerEntry entry) {
        store.put(entry.getEntryId(), entry);
        return entry;
    }
}
