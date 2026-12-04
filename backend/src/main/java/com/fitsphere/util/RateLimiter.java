package com.fitsphere.util;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Thread-safe in-memory sliding-window rate limiter keyed by user ID.
 *
 * <p>Protects external AI API endpoints from burst abuse per authenticated
 * member without requiring additional database tables.</p>
 */
public class RateLimiter {

    private static final int CLEANUP_THRESHOLD = 256;

    private final int maxRequests;
    private final long windowMillis;
    private final LongSupplier clock;
    private final Map<Long, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public RateLimiter(int maxRequests, int windowSeconds) {
        this(maxRequests, windowSeconds, System::currentTimeMillis);
    }

    RateLimiter(int maxRequests, int windowSeconds, LongSupplier clock) {
        this.maxRequests = Math.max(1, maxRequests);
        this.windowMillis = Math.max(1L, windowSeconds) * 1000L;
        this.clock = clock;
    }

    /**
     * Records a request for {@code userId} or throws {@link ApiException}
     * (429 RATE_LIMIT_EXCEEDED) when the sliding window limit is reached.
     */
    public void checkAndRecord(long userId) {
        long now = clock.getAsLong();
        long cutoff = now - windowMillis;

        if (buckets.size() > CLEANUP_THRESHOLD) {
            pruneStaleBuckets(cutoff);
        }

        Deque<Long> timestamps = buckets.computeIfAbsent(userId, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                throw ApiException.rateLimitExceeded(
                        "You are sending messages too quickly. Please wait a moment before trying again.");
            }
            timestamps.addLast(now);
        }
    }

    private void pruneStaleBuckets(long cutoff) {
        Iterator<Map.Entry<Long, Deque<Long>>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            Deque<Long> deque = it.next().getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && deque.peekFirst() <= cutoff) {
                    deque.pollFirst();
                }
                if (deque.isEmpty()) {
                    it.remove();
                }
            }
        }
    }
}
