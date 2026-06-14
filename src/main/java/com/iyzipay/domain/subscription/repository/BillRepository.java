package com.iyzipay.domain.subscription.repository;

import com.iyzipay.domain.subscription.model.entity.Bill;

import java.util.List;
import java.util.Optional;

public interface BillRepository {

    Optional<Bill> findByBillId(String billId);

    List<Bill> findBySubscriptionReferenceCode(String subscriptionReferenceCode);

    List<Bill> findOverdueBills();

    List<Bill> findBillsToRetry();

    Bill save(Bill bill);
}
