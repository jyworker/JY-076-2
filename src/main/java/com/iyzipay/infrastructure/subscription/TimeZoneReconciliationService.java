package com.iyzipay.infrastructure.subscription;

import com.iyzipay.domain.subscription.model.entity.LedgerEntry;
import com.iyzipay.domain.subscription.repository.LedgerRepository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class TimeZoneReconciliationService {

    private final LedgerRepository ledgerRepository;
    private final ZoneId defaultZone;

    public TimeZoneReconciliationService(LedgerRepository ledgerRepository, ZoneId defaultZone) {
        this.ledgerRepository = ledgerRepository;
        this.defaultZone = defaultZone;
    }

    public ReconciliationResult reconcile(String subscriptionReferenceCode,
                                          LocalDate localDate,
                                          ZoneId sourceZone,
                                          ZoneId targetZone) {

        ZonedDateTime sourceStart = localDate.atStartOfDay(sourceZone);
        ZonedDateTime sourceEnd = localDate.plusDays(1).atStartOfDay(sourceZone);

        ZonedDateTime targetStart = localDate.atStartOfDay(targetZone);
        ZonedDateTime targetEnd = localDate.plusDays(1).atStartOfDay(targetZone);

        List<LedgerEntry> entries = ledgerRepository.findBySubscriptionReferenceCode(
                subscriptionReferenceCode);

        Map<String, BigDecimal> sourceZoneTotals = calculateTotalsByType(entries, sourceStart, sourceEnd, sourceZone);
        Map<String, BigDecimal> targetZoneTotals = calculateTotalsByType(entries, targetStart, targetEnd, targetZone);

        BigDecimal sourceTotal = sourceZoneTotals.getOrDefault("TOTAL", BigDecimal.ZERO);
        BigDecimal targetTotal = targetZoneTotals.getOrDefault("TOTAL", BigDecimal.ZERO);

        boolean isConsistent = sourceTotal.compareTo(targetTotal) == 0;

        return new ReconciliationResult(
                subscriptionReferenceCode,
                localDate,
                sourceZone,
                targetZone,
                sourceTotal,
                targetTotal,
                sourceZoneTotals,
                targetZoneTotals,
                isConsistent
        );
    }

    public boolean checkConsistency(String subscriptionReferenceCode,
                                     LocalDate date,
                                     ZoneId... zones) {
        if (zones == null || zones.length < 2) {
            return true;
        }

        ZoneId baseZone = zones[0];
        BigDecimal baseTotal = calculateDailyTotal(subscriptionReferenceCode, date, baseZone);

        for (int i = 1; i < zones.length; i++) {
            BigDecimal zoneTotal = calculateDailyTotal(subscriptionReferenceCode, date, zones[i]);
            if (baseTotal.compareTo(zoneTotal) != 0) {
                return false;
            }
        }

        return true;
    }

    public BigDecimal calculateDailyTotal(String subscriptionReferenceCode,
                                           LocalDate date,
                                           ZoneId zoneId) {
        ZonedDateTime startOfDay = date.atStartOfDay(zoneId);
        ZonedDateTime endOfDay = date.plusDays(1).atStartOfDay(zoneId);

        List<LedgerEntry> entries = ledgerRepository.findBySubscriptionReferenceCode(
                subscriptionReferenceCode);

        BigDecimal total = BigDecimal.ZERO;
        for (LedgerEntry entry : entries) {
            ZonedDateTime entryTime = entry.getEffectiveTimeInZone(zoneId);
            if (!entryTime.isBefore(startOfDay) && entryTime.isBefore(endOfDay)) {
                if (entry.getType().name().contains("CHARGE")
                        || entry.getType().name().contains("DEBIT")) {
                    total = total.add(entry.getAmount().getAmount());
                } else {
                    total = total.subtract(entry.getAmount().getAmount());
                }
            }
        }
        return total;
    }

    public Map<String, BigDecimal> calculateTotalsByType(List<LedgerEntry> entries,
                                                          ZonedDateTime start,
                                                          ZonedDateTime end,
                                                          ZoneId zoneId) {
        Map<String, BigDecimal> totals = new HashMap<>();
        BigDecimal total = BigDecimal.ZERO;

        for (LedgerEntry entry : entries) {
            ZonedDateTime entryTime = entry.getEffectiveTimeInZone(zoneId);
            if (!entryTime.isBefore(start) && entryTime.isBefore(end)) {
                String type = entry.getType().getCode();
                BigDecimal amount = entry.getAmount().getAmount();
                totals.merge(type, amount, BigDecimal::add);

                if (entry.getType().name().contains("CHARGE")
                        || entry.getType().name().contains("DEBIT")) {
                    total = total.add(amount);
                } else {
                    total = total.subtract(amount);
                }
            }
        }

        totals.put("TOTAL", total);
        return totals;
    }

    public ZonedDateTime convertToZone(ZonedDateTime dateTime, ZoneId targetZone) {
        return dateTime.withZoneSameInstant(targetZone);
    }

    public ZonedDateTime getStartOfDay(LocalDate date, ZoneId zoneId) {
        return date.atStartOfDay(zoneId);
    }

    public ZonedDateTime getEndOfDay(LocalDate date, ZoneId zoneId) {
        return date.plusDays(1).atStartOfDay(zoneId).minusNanos(1);
    }

    public boolean isSameDay(ZonedDateTime dateTime, LocalDate localDate, ZoneId zoneId) {
        LocalDate convertedDate = dateTime.withZoneSameInstant(zoneId).toLocalDate();
        return convertedDate.equals(localDate);
    }

    public ReconciliationSummary summarize(String subscriptionReferenceCode,
                                            LocalDate startDate,
                                            LocalDate endDate,
                                            ZoneId zoneId) {
        ZonedDateTime start = startDate.atStartOfDay(zoneId);
        ZonedDateTime end = endDate.plusDays(1).atStartOfDay(zoneId);

        List<LedgerEntry> entries = ledgerRepository.findBySubscriptionReferenceCode(
                subscriptionReferenceCode);

        BigDecimal totalCharges = BigDecimal.ZERO;
        BigDecimal totalCredits = BigDecimal.ZERO;
        int transactionCount = 0;

        for (LedgerEntry entry : entries) {
            ZonedDateTime entryTime = entry.getEffectiveTimeInZone(zoneId);
            if (!entryTime.isBefore(start) && entryTime.isBefore(end)) {
                transactionCount++;
                if (entry.getType().name().contains("CHARGE")
                        || entry.getType().name().contains("DEBIT")) {
                    totalCharges = totalCharges.add(entry.getAmount().getAmount());
                } else {
                    totalCredits = totalCredits.add(entry.getAmount().getAmount());
                }
            }
        }

        return new ReconciliationSummary(
                subscriptionReferenceCode,
                startDate,
                endDate,
                zoneId,
                totalCharges,
                totalCredits,
                totalCharges.subtract(totalCredits),
                transactionCount
        );
    }

    public ZoneId getDefaultZone() {
        return defaultZone;
    }

    public static class ReconciliationResult {
        private final String subscriptionReferenceCode;
        private final LocalDate date;
        private final ZoneId sourceZone;
        private final ZoneId targetZone;
        private final BigDecimal sourceTotal;
        private final BigDecimal targetTotal;
        private final Map<String, BigDecimal> sourceZoneTotals;
        private final Map<String, BigDecimal> targetZoneTotals;
        private final boolean consistent;

        public ReconciliationResult(String subscriptionReferenceCode,
                                    LocalDate date,
                                    ZoneId sourceZone,
                                    ZoneId targetZone,
                                    BigDecimal sourceTotal,
                                    BigDecimal targetTotal,
                                    Map<String, BigDecimal> sourceZoneTotals,
                                    Map<String, BigDecimal> targetZoneTotals,
                                    boolean consistent) {
            this.subscriptionReferenceCode = subscriptionReferenceCode;
            this.date = date;
            this.sourceZone = sourceZone;
            this.targetZone = targetZone;
            this.sourceTotal = sourceTotal;
            this.targetTotal = targetTotal;
            this.sourceZoneTotals = sourceZoneTotals;
            this.targetZoneTotals = targetZoneTotals;
            this.consistent = consistent;
        }

        public String getSubscriptionReferenceCode() {
            return subscriptionReferenceCode;
        }

        public LocalDate getDate() {
            return date;
        }

        public ZoneId getSourceZone() {
            return sourceZone;
        }

        public ZoneId getTargetZone() {
            return targetZone;
        }

        public BigDecimal getSourceTotal() {
            return sourceTotal;
        }

        public BigDecimal getTargetTotal() {
            return targetTotal;
        }

        public Map<String, BigDecimal> getSourceZoneTotals() {
            return sourceZoneTotals;
        }

        public Map<String, BigDecimal> getTargetZoneTotals() {
            return targetZoneTotals;
        }

        public boolean isConsistent() {
            return consistent;
        }

        public BigDecimal getDifference() {
            return sourceTotal.subtract(targetTotal);
        }
    }

    public static class ReconciliationSummary {
        private final String subscriptionReferenceCode;
        private final LocalDate startDate;
        private final LocalDate endDate;
        private final ZoneId zoneId;
        private final BigDecimal totalCharges;
        private final BigDecimal totalCredits;
        private final BigDecimal netAmount;
        private final int transactionCount;

        public ReconciliationSummary(String subscriptionReferenceCode,
                                     LocalDate startDate,
                                     LocalDate endDate,
                                     ZoneId zoneId,
                                     BigDecimal totalCharges,
                                     BigDecimal totalCredits,
                                     BigDecimal netAmount,
                                     int transactionCount) {
            this.subscriptionReferenceCode = subscriptionReferenceCode;
            this.startDate = startDate;
            this.endDate = endDate;
            this.zoneId = zoneId;
            this.totalCharges = totalCharges;
            this.totalCredits = totalCredits;
            this.netAmount = netAmount;
            this.transactionCount = transactionCount;
        }

        public String getSubscriptionReferenceCode() {
            return subscriptionReferenceCode;
        }

        public LocalDate getStartDate() {
            return startDate;
        }

        public LocalDate getEndDate() {
            return endDate;
        }

        public ZoneId getZoneId() {
            return zoneId;
        }

        public BigDecimal getTotalCharges() {
            return totalCharges;
        }

        public BigDecimal getTotalCredits() {
            return totalCredits;
        }

        public BigDecimal getNetAmount() {
            return netAmount;
        }

        public int getTransactionCount() {
            return transactionCount;
        }
    }
}
