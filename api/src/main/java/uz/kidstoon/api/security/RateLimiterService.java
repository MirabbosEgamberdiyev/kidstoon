package uz.kidstoon.api.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Multi-tier Bucket4j Rate Limiting service with bounded LRU bucket caches enforcing limits per:
 * 1. IP address on unauthenticated/auth/MFA/refresh endpoints (10 req/min)
 * 2. Authenticated user/token on standard endpoints (60 req/min)
 * 3. Tenant on pipeline job generation (10 req/min)
 */
@Slf4j
@Service
public class RateLimiterService {

    private static final int MAX_BUCKET_ENTRIES = 20_000;

    private final Map<String, Bucket> ipAuthBuckets = createBoundedMap();
    private final Map<String, Bucket> userApiBuckets = createBoundedMap();
    private final Map<String, Bucket> tenantJobBuckets = createBoundedMap();

    private static Map<String, Bucket> createBoundedMap() {
        return Collections.synchronizedMap(new LinkedHashMap<>(256, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Bucket> eldest) {
                return size() > MAX_BUCKET_ENTRIES;
            }
        });
    }

    private static Bucket buildBucket(long capacityPerMinute) {
        Bandwidth limit = Bandwidth.builder()
                .capacity(capacityPerMinute)
                .refillGreedy(capacityPerMinute, Duration.ofMinutes(1))
                .build();
        return Bucket.builder().addLimit(limit).build();
    }

    // 1. IP Auth Rate Limit: 10 requests / minute
    public ConsumptionProbe probeAuthLimit(String ip) {
        Bucket bucket = ipAuthBuckets.computeIfAbsent(ip, k -> buildBucket(10));
        return bucket.tryConsumeAndReturnRemaining(1);
    }

    // 2. User API Rate Limit: 60 requests / minute
    public ConsumptionProbe probeUserLimit(String userKey) {
        Bucket bucket = userApiBuckets.computeIfAbsent(userKey, k -> buildBucket(60));
        return bucket.tryConsumeAndReturnRemaining(1);
    }

    // 3. Tenant Pipeline Jobs Limit: 10 job creation requests / minute
    public ConsumptionProbe probeTenantJobLimit(String tenantId) {
        Bucket bucket = tenantJobBuckets.computeIfAbsent(tenantId, k -> buildBucket(10));
        return bucket.tryConsumeAndReturnRemaining(1);
    }
}
