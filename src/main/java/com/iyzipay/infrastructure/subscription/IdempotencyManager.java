package com.iyzipay.infrastructure.subscription;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public class IdempotencyManager {

    private final Map<String, IdempotencyEntry> store;
    private final long defaultTtlSeconds;
    private static final long DEFAULT_TTL = 86400;

    public IdempotencyManager() {
        this(DEFAULT_TTL);
    }

    public IdempotencyManager(long defaultTtlSeconds) {
        this.store = new ConcurrentHashMap<>();
        this.defaultTtlSeconds = defaultTtlSeconds;
    }

    public boolean tryAcquire(String key, String operationType) {
        return tryAcquire(key, operationType, defaultTtlSeconds);
    }

    public boolean tryAcquire(String key, String operationType, long ttlSeconds) {
        String compositeKey = buildCompositeKey(key, operationType);
        long now = System.currentTimeMillis();

        IdempotencyEntry existing = store.get(compositeKey);

        if (existing != null) {
            if (!isExpired(existing, now)) {
                return false;
            }
            store.remove(compositeKey, existing);
        }

        IdempotencyEntry newEntry = new IdempotencyEntry(
                compositeKey,
                operationType,
                now,
                now + ttlSeconds * 1000,
                IdempotencyStatus.PROCESSING
        );

        IdempotencyEntry previous = store.putIfAbsent(compositeKey, newEntry);
        return previous == null || isExpired(previous, now);
    }

    public void markSuccess(String key, String operationType, String resultId) {
        String compositeKey = buildCompositeKey(key, operationType);
        IdempotencyEntry entry = store.get(compositeKey);
        if (entry != null) {
            entry.setStatus(IdempotencyStatus.SUCCESS);
            entry.setResultId(resultId);
            entry.setCompletedAt(System.currentTimeMillis());
        }
    }

    public void markFailed(String key, String operationType, String errorMessage) {
        String compositeKey = buildCompositeKey(key, operationType);
        IdempotencyEntry entry = store.get(compositeKey);
        if (entry != null) {
            entry.setStatus(IdempotencyStatus.FAILED);
            entry.setErrorMessage(errorMessage);
            entry.setCompletedAt(System.currentTimeMillis());
        }
    }

    public IdempotencyResult getResult(String key, String operationType) {
        String compositeKey = buildCompositeKey(key, operationType);
        IdempotencyEntry entry = store.get(compositeKey);

        if (entry == null) {
            return IdempotencyResult.notFound();
        }

        long now = System.currentTimeMillis();
        if (isExpired(entry, now)) {
            store.remove(compositeKey, entry);
            return IdempotencyResult.notFound();
        }

        return new IdempotencyResult(
                true,
                entry.getStatus(),
                entry.getResultId(),
                entry.getErrorMessage(),
                entry.getCreatedAt()
        );
    }

    public boolean isProcessing(String key, String operationType) {
        IdempotencyResult result = getResult(key, operationType);
        return result.exists && result.status == IdempotencyStatus.PROCESSING;
    }

    public void release(String key, String operationType) {
        String compositeKey = buildCompositeKey(key, operationType);
        store.remove(compositeKey);
    }

    public void cleanupExpired() {
        long now = System.currentTimeMillis();
        store.entrySet().removeIf(entry -> isExpired(entry.getValue(), now));
    }

    public int getActiveCount() {
        cleanupExpired();
        return store.size();
    }

    public String generateKey(String... components) {
        if (components == null || components.length == 0) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < components.length; i++) {
            if (i > 0) {
                sb.append(":");
            }
            sb.append(components[i] != null ? components[i] : "");
        }
        return sb.toString();
    }

    private String buildCompositeKey(String key, String operationType) {
        return operationType + ":" + key;
    }

    private boolean isExpired(IdempotencyEntry entry, long now) {
        return now > entry.expiresAt;
    }

    public enum IdempotencyStatus {
        PROCESSING,
        SUCCESS,
        FAILED
    }

    public static class IdempotencyEntry {
        private final String key;
        private final String operationType;
        private final long createdAt;
        private final long expiresAt;
        private volatile IdempotencyStatus status;
        private volatile String resultId;
        private volatile String errorMessage;
        private volatile long completedAt;

        public IdempotencyEntry(String key, String operationType,
                               long createdAt, long expiresAt,
                               IdempotencyStatus status) {
            this.key = key;
            this.operationType = operationType;
            this.createdAt = createdAt;
            this.expiresAt = expiresAt;
            this.status = status;
        }

        public String getKey() {
            return key;
        }

        public String getOperationType() {
            return operationType;
        }

        public long getCreatedAt() {
            return createdAt;
        }

        public long getExpiresAt() {
            return expiresAt;
        }

        public IdempotencyStatus getStatus() {
            return status;
        }

        public void setStatus(IdempotencyStatus status) {
            this.status = status;
        }

        public String getResultId() {
            return resultId;
        }

        public void setResultId(String resultId) {
            this.resultId = resultId;
        }

        public String getErrorMessage() {
            return errorMessage;
        }

        public void setErrorMessage(String errorMessage) {
            this.errorMessage = errorMessage;
        }

        public long getCompletedAt() {
            return completedAt;
        }

        public void setCompletedAt(long completedAt) {
            this.completedAt = completedAt;
        }
    }

    public static class IdempotencyResult {
        private final boolean exists;
        private final IdempotencyStatus status;
        private final String resultId;
        private final String errorMessage;
        private final long createdAt;

        private IdempotencyResult(boolean exists, IdempotencyStatus status,
                                  String resultId, String errorMessage, long createdAt) {
            this.exists = exists;
            this.status = status;
            this.resultId = resultId;
            this.errorMessage = errorMessage;
            this.createdAt = createdAt;
        }

        public static IdempotencyResult notFound() {
            return new IdempotencyResult(false, null, null, null, 0);
        }

        public boolean isExists() {
            return exists;
        }

        public IdempotencyStatus getStatus() {
            return status;
        }

        public String getResultId() {
            return resultId;
        }

        public String getErrorMessage() {
            return errorMessage;
        }

        public long getCreatedAt() {
            return createdAt;
        }
    }
}
