package com.iyzipay.application.subscription;

import com.iyzipay.Options;
import com.iyzipay.domain.subscription.model.aggregate.SubscriptionAggregate;
import com.iyzipay.domain.subscription.model.entity.PlanVersion;
import com.iyzipay.domain.subscription.repository.BillRepository;
import com.iyzipay.domain.subscription.repository.LedgerRepository;
import com.iyzipay.domain.subscription.repository.PlanVersionRepository;
import com.iyzipay.domain.subscription.repository.SubscriptionRepository;
import com.iyzipay.domain.subscription.service.BillingService;
import com.iyzipay.domain.subscription.service.PaymentRetryService;
import com.iyzipay.domain.subscription.service.PlanVersioningService;
import com.iyzipay.domain.subscription.service.SubscriptionDomainService;
import com.iyzipay.domain.subscription.service.TrialService;
import com.iyzipay.infrastructure.subscription.CallbackSignatureVerifier;
import com.iyzipay.infrastructure.subscription.IdempotencyManager;
import com.iyzipay.infrastructure.subscription.InMemoryBillRepository;
import com.iyzipay.infrastructure.subscription.InMemoryLedgerRepository;
import com.iyzipay.infrastructure.subscription.PlanVersionResourceAdapter;
import com.iyzipay.infrastructure.subscription.SubscriptionResourceAdapter;
import com.iyzipay.infrastructure.subscription.TimeZoneReconciliationService;

import java.time.ZoneId;

public class SubscriptionServiceFactory {

    private SubscriptionServiceFactory() {
    }

    public static SubscriptionApplicationService create(Options options) {
        return create(options, ZoneId.systemDefault());
    }

    public static SubscriptionApplicationService create(Options options, ZoneId defaultZone) {
        PlanVersionResourceAdapter planVersionAdapter = new PlanVersionResourceAdapter(options);
        SubscriptionResourceAdapter subscriptionAdapter = new SubscriptionResourceAdapter(
                options, planVersionAdapter);
        InMemoryBillRepository billRepository = new InMemoryBillRepository();
        InMemoryLedgerRepository ledgerRepository = new InMemoryLedgerRepository();

        return createWithRepositories(
                subscriptionAdapter,
                planVersionAdapter,
                billRepository,
                ledgerRepository,
                options.getSecretKey(),
                defaultZone
        );
    }

    public static SubscriptionApplicationService createWithRepositories(
            SubscriptionRepository subscriptionRepository,
            PlanVersionRepository planVersionRepository,
            BillRepository billRepository,
            LedgerRepository ledgerRepository,
            String secretKey,
            ZoneId defaultZone) {

        PlanVersioningService planVersioningService = new PlanVersioningService(planVersionRepository);

        BillingService billingService = new BillingService(
                subscriptionRepository, billRepository, planVersioningService);

        PaymentRetryService paymentRetryService = new PaymentRetryService(
                subscriptionRepository, billRepository);

        TrialService trialService = new TrialService(
                subscriptionRepository, planVersioningService);

        SubscriptionDomainService subscriptionDomainService = new SubscriptionDomainService(
                subscriptionRepository, planVersioningService, billingService);

        CallbackSignatureVerifier signatureVerifier = new CallbackSignatureVerifier(secretKey);
        IdempotencyManager idempotencyManager = new IdempotencyManager();
        TimeZoneReconciliationService reconciliationService = new TimeZoneReconciliationService(
                ledgerRepository, defaultZone);

        return new SubscriptionApplicationService(
                subscriptionDomainService,
                planVersioningService,
                billingService,
                paymentRetryService,
                trialService,
                signatureVerifier,
                idempotencyManager,
                reconciliationService
        );
    }

    public static SubscriptionApplicationService createInMemory(String secretKey) {
        return createInMemory(secretKey, ZoneId.systemDefault());
    }

    public static SubscriptionApplicationService createInMemory(String secretKey, ZoneId defaultZone) {
        InMemoryPlanVersionRepository planVersionRepository = new InMemoryPlanVersionRepository();
        InMemorySubscriptionRepository subscriptionRepository = new InMemorySubscriptionRepository();
        InMemoryBillRepository billRepository = new InMemoryBillRepository();
        InMemoryLedgerRepository ledgerRepository = new InMemoryLedgerRepository();

        return createWithRepositories(
                subscriptionRepository,
                planVersionRepository,
                billRepository,
                ledgerRepository,
                secretKey,
                defaultZone
        );
    }

    private static class InMemoryPlanVersionRepository
            extends InMemoryBaseRepository<PlanVersion>
            implements PlanVersionRepository {

        private final java.util.Map<String, java.util.List<PlanVersion>> planIndex = new java.util.concurrent.ConcurrentHashMap<>();

        @Override
        public java.util.Optional<PlanVersion> findByVersionId(String versionId) {
            return findById(versionId);
        }

        @Override
        public java.util.Optional<PlanVersion> findLatestByPlanReferenceCode(String planReferenceCode) {
            java.util.List<PlanVersion> versions = planIndex.get(planReferenceCode);
            if (versions == null || versions.isEmpty()) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(versions.get(versions.size() - 1));
        }

        @Override
        public java.util.List<PlanVersion> findAllByPlanReferenceCode(String planReferenceCode) {
            java.util.List<PlanVersion> versions = planIndex.get(planReferenceCode);
            return versions != null ? new java.util.ArrayList<>(versions) : new java.util.ArrayList<>();
        }

        @Override
        public java.util.Optional<PlanVersion> findByPlanReferenceCodeAndVersion(
                String planReferenceCode, int version) {
            java.util.List<PlanVersion> versions = planIndex.get(planReferenceCode);
            if (versions != null) {
                for (PlanVersion pv : versions) {
                    if (pv.getVersion() == version) {
                        return java.util.Optional.of(pv);
                    }
                }
            }
            return java.util.Optional.empty();
        }

        @Override
        public java.util.List<PlanVersion> findEffectiveAt(java.time.ZonedDateTime dateTime) {
            java.util.List<PlanVersion> effective = new java.util.ArrayList<>();
            for (PlanVersion pv : store.values()) {
                if (pv.isEffectiveAt(dateTime)) {
                    effective.add(pv);
                }
            }
            return effective;
        }

        @Override
        public PlanVersion save(PlanVersion planVersion) {
            String planCode = planVersion.getPlanReferenceCode();
            java.util.List<PlanVersion> versions = planIndex.computeIfAbsent(
                    planCode, k -> new java.util.ArrayList<>());

            boolean found = false;
            for (int i = 0; i < versions.size(); i++) {
                if (versions.get(i).getVersion() == planVersion.getVersion()) {
                    versions.set(i, planVersion);
                    found = true;
                    break;
                }
            }
            if (!found) {
                versions.add(planVersion);
            }
            java.util.Collections.sort(versions, (a, b) -> Integer.compare(a.getVersion(), b.getVersion()));

            return super.save(planVersion.getVersionId(), planVersion);
        }

        @Override
        protected String getId(PlanVersion entity) {
            return entity.getVersionId();
        }
    }

    private static class InMemorySubscriptionRepository
            extends InMemoryBaseRepository<SubscriptionAggregate>
            implements SubscriptionRepository {

        @Override
        public java.util.Optional<SubscriptionAggregate> findByReferenceCode(String referenceCode) {
            return findById(referenceCode);
        }

        @Override
        public boolean existsByReferenceCode(String referenceCode) {
            return store.containsKey(referenceCode);
        }

        @Override
        public SubscriptionAggregate save(SubscriptionAggregate subscription) {
            return super.save(subscription.getReferenceCode(), subscription);
        }

        @Override
        protected String getId(SubscriptionAggregate entity) {
            return entity.getReferenceCode();
        }
    }

    private abstract static class InMemoryBaseRepository<T> {
        protected final java.util.Map<String, T> store = new java.util.concurrent.ConcurrentHashMap<>();

        protected java.util.Optional<T> findById(String id) {
            return java.util.Optional.ofNullable(store.get(id));
        }

        protected T save(String id, T entity) {
            store.put(id, entity);
            return entity;
        }

        protected abstract String getId(T entity);
    }
}
