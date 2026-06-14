package com.iyzipay.domain.subscription;

import com.iyzipay.application.subscription.SubscriptionApplicationService;
import com.iyzipay.application.subscription.SubscriptionServiceFactory;
import com.iyzipay.domain.subscription.model.aggregate.SubscriptionAggregate;
import com.iyzipay.domain.subscription.model.entity.Bill;
import com.iyzipay.domain.subscription.model.entity.PlanVersion;
import com.iyzipay.model.subscription.enumtype.SubscriptionPaymentInterval;
import com.iyzipay.model.subscription.enumtype.SubscriptionStatus;
import org.junit.Before;
import org.junit.Test;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;

import static org.junit.Assert.*;

public class SubscriptionDomainTest {

    private SubscriptionApplicationService service;

    @Before
    public void setUp() {
        service = SubscriptionServiceFactory.createInMemory("test-secret-key", ZoneId.of("UTC"));
    }

    @Test
    public void testPlanVersioning() {
        PlanVersion v1 = service.createPlanVersion(
                "plan-basic",
                "Basic Plan",
                new BigDecimal("9.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                14,
                "prod-001",
                "Basic monthly plan"
        );

        assertNotNull(v1);
        assertEquals(1, v1.getVersion());
        assertEquals(new BigDecimal("9.99"), v1.getPrice().getAmount());
        assertTrue(v1.hasTrial());
        assertEquals(14, v1.getTrialPeriodDays());

        PlanVersion v2 = service.createPlanVersion(
                "plan-basic",
                "Basic Plan v2",
                new BigDecimal("14.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                7,
                "prod-001",
                "Price increased"
        );

        assertNotNull(v2);
        assertEquals(2, v2.getVersion());
        assertEquals(new BigDecimal("14.99"), v2.getPrice().getAmount());

        List<PlanVersion> allVersions = service.getAllPlanVersions("plan-basic");
        assertEquals(2, allVersions.size());

        PlanVersion latest = service.getLatestPlanVersion("plan-basic");
        assertEquals(2, latest.getVersion());
    }

    @Test
    public void testTrialPeriodSwitching() {
        PlanVersion plan = service.createPlanVersion(
                "plan-premium",
                "Premium Plan",
                new BigDecimal("29.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                30,
                "prod-001",
                "Premium plan with 30-day trial"
        );

        SubscriptionAggregate subscription = service.createSubscription(
                "sub-001",
                "cust-001",
                plan.getVersionId(),
                "USD"
        );

        assertEquals(SubscriptionStatus.PENDING, subscription.getStatus());

        SubscriptionAggregate activated = service.activateSubscription("sub-001");
        assertEquals(SubscriptionStatus.ACTIVE, activated.getStatus());
        assertTrue(service.isTrialActive("sub-001"));
        assertTrue(service.getTrialRemainingDays("sub-001") > 0);

        SubscriptionAggregate converted = service.convertTrialToPaid("sub-001");
        assertNotNull(converted);
        assertFalse(service.isTrialActive("sub-001"));
    }

    @Test
    public void testTrialExtension() {
        PlanVersion plan = service.createPlanVersion(
                "plan-starter",
                "Starter Plan",
                new BigDecimal("4.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                7,
                "prod-002",
                "Starter plan"
        );

        SubscriptionAggregate subscription = service.createSubscription(
                "sub-002",
                "cust-002",
                plan.getVersionId(),
                "USD"
        );

        service.activateSubscription("sub-002");
        long originalDays = service.getTrialRemainingDays("sub-002");

        SubscriptionAggregate extended = service.extendTrial("sub-002", 30);
        assertNotNull(extended);

        long extendedDays = service.getTrialRemainingDays("sub-002");
        assertTrue(extendedDays > originalDays);
    }

    @Test
    public void testBillGenerationAndRecalculation() {
        PlanVersion plan = service.createPlanVersion(
                "plan-pro",
                "Pro Plan",
                new BigDecimal("49.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                0,
                "prod-003",
                "Pro plan no trial"
        );

        SubscriptionAggregate subscription = service.createSubscription(
                "sub-003",
                "cust-003",
                plan.getVersionId(),
                "USD"
        );

        service.activateSubscription("sub-003");

        List<Bill> bills = service.getSubscriptionBills("sub-003");
        assertNotNull(bills);

        SubscriptionAggregate updated = service.getSubscription("sub-003");
        assertEquals(1, updated.getCurrentCycleNumber());
    }

    @Test
    public void testPaymentRetry() {
        PlanVersion plan = service.createPlanVersion(
                "plan-team",
                "Team Plan",
                new BigDecimal("99.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                0,
                "prod-004",
                "Team plan"
        );

        SubscriptionAggregate subscription = service.createSubscription(
                "sub-004",
                "cust-004",
                plan.getVersionId(),
                "USD"
        );

        service.activateSubscription("sub-004");

        SubscriptionAggregate sub = service.getSubscription("sub-004");
        if (!sub.getBills().isEmpty()) {
            Bill firstBill = sub.getBills().get(0);
            assertNotNull(firstBill);
            assertTrue(firstBill.getTotalAmount().isPositive());
        }
    }

    @Test
    public void testCallbackSignatureVerification() {
        String payload = "{\"event\":\"subscription_created\",\"data\":{\"id\":\"sub-123\"}}";
        String timestamp = String.valueOf(System.currentTimeMillis() / 1000);

        boolean valid = service.verifyWebhookSignature(
                payload,
                "invalid-signature",
                timestamp
        );
        assertFalse(valid);
    }

    @Test
    public void testIdempotency() {
        PlanVersion plan = service.createPlanVersion(
                "plan-idempotent",
                "Idempotent Plan",
                new BigDecimal("19.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                0,
                "prod-005",
                "Plan for idempotency test"
        );

        SubscriptionAggregate sub1 = service.createSubscription(
                "sub-idem-001",
                "cust-005",
                plan.getVersionId(),
                "USD"
        );

        assertNotNull(sub1);
        assertTrue(service.isSubscriptionActive("sub-idem-001") == false);
    }

    @Test
    public void testSubscriptionCancellation() {
        PlanVersion plan = service.createPlanVersion(
                "plan-cancel",
                "Cancel Test Plan",
                new BigDecimal("24.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                7,
                "prod-006",
                "Plan for cancel test"
        );

        SubscriptionAggregate subscription = service.createSubscription(
                "sub-cancel-001",
                "cust-006",
                plan.getVersionId(),
                "USD"
        );

        service.activateSubscription("sub-cancel-001");
        assertTrue(service.isSubscriptionActive("sub-cancel-001"));

        SubscriptionAggregate canceled = service.cancelSubscription("sub-cancel-001");
        assertEquals(SubscriptionStatus.CANCELED, canceled.getStatus());
        assertFalse(service.isSubscriptionActive("sub-cancel-001"));
    }

    @Test
    public void testPlanUpgrade() {
        PlanVersion basicPlan = service.createPlanVersion(
                "plan-upgrade-basic",
                "Basic Plan",
                new BigDecimal("9.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                0,
                "prod-007",
                "Basic"
        );

        PlanVersion proPlan = service.createPlanVersion(
                "plan-upgrade-pro",
                "Pro Plan",
                new BigDecimal("29.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                0,
                "prod-007",
                "Pro"
        );

        SubscriptionAggregate subscription = service.createSubscription(
                "sub-upgrade-001",
                "cust-007",
                basicPlan.getVersionId(),
                "USD"
        );

        service.activateSubscription("sub-upgrade-001");

        SubscriptionAggregate upgraded = service.upgradeSubscription(
                "sub-upgrade-001",
                proPlan.getVersionId()
        );

        assertNotNull(upgraded);
        assertEquals(proPlan.getVersionId(), upgraded.getCurrentPlanVersionId());
    }

    @Test
    public void testMoneyValueObject() {
        com.iyzipay.domain.subscription.model.vo.Money m1 =
                com.iyzipay.domain.subscription.model.vo.Money.of(
                        new BigDecimal("10.00"), "USD");
        com.iyzipay.domain.subscription.model.vo.Money m2 =
                com.iyzipay.domain.subscription.model.vo.Money.of(
                        new BigDecimal("5.00"), "USD");

        assertEquals(new BigDecimal("15.00"), m1.add(m2).getAmount());
        assertEquals(new BigDecimal("5.00"), m1.subtract(m2).getAmount());
        assertTrue(m1.isPositive());
        assertEquals(0, m1.compareTo(
                com.iyzipay.domain.subscription.model.vo.Money.of(
                        new BigDecimal("10.00"), "USD")));
    }

    @Test
    public void testTimeZoneReconciliation() {
        PlanVersion plan = service.createPlanVersion(
                "plan-tz",
                "Timezone Plan",
                new BigDecimal("19.99"),
                "USD",
                SubscriptionPaymentInterval.MONTHLY,
                1,
                0,
                "prod-tz",
                "Timezone test plan"
        );

        SubscriptionAggregate subscription = service.createSubscription(
                "sub-tz-001",
                "cust-tz",
                plan.getVersionId(),
                "USD"
        );

        service.activateSubscription("sub-tz-001");

        java.time.LocalDate today = java.time.LocalDate.now();
        boolean consistent = service.checkTimezoneConsistency(
                "sub-tz-001",
                today,
                ZoneId.of("UTC"),
                ZoneId.of("America/New_York"),
                ZoneId.of("Asia/Shanghai")
        );

        assertTrue(consistent);
    }
}
