package com.iyzipay.domain.subscription.repository;

import com.iyzipay.domain.subscription.model.aggregate.SubscriptionAggregate;

import java.util.Optional;

public interface SubscriptionRepository {

    Optional<SubscriptionAggregate> findByReferenceCode(String referenceCode);

    SubscriptionAggregate save(SubscriptionAggregate subscription);

    boolean existsByReferenceCode(String referenceCode);
}
