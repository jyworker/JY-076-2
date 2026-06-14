package com.iyzipay.domain.subscription.repository;

import com.iyzipay.domain.subscription.model.entity.LedgerEntry;

import java.time.ZonedDateTime;
import java.util.List;

public interface LedgerRepository {

    List<LedgerEntry> findBySubscriptionReferenceCode(String subscriptionReferenceCode);

    List<LedgerEntry> findByBillId(String billId);

    List<LedgerEntry> findByDateRange(ZonedDateTime start, ZonedDateTime end);

    LedgerEntry save(LedgerEntry entry);
}
