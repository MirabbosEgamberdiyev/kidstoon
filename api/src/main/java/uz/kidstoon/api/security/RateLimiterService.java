package uz.kidstoon.api.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import io.github.bucket4j.Refill;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Multi-tier Bucket4j Rate Limiting service enforcing limits per:
 * 1. IP address on unauthenticated/auth endpoints (10 req/min)
 * 2. Authenticated user/token on standard endpoints (60 req/min)
 * 3. Tenant on pipeline job generation (10 req/min)
 */
@Slf4j
@Service
public class RateLimiterService {

    private final Map<String, Bucket> ipAuthBuckets = new ConcurrentHashMap<>();
    private final Map<String, Bucket> userApiBuckets = new ConcurrentHashMap<>();
    private final Map<String, Bucket> tenantJobBuckets = new ConcurrentHashMap<>();

    // 1. IP Auth Rate Limit: 10 requests / minute
    public ConsumptionProbe probeAuthLimit(String ip) {
        Bucket bucket = ipAuthBuckets.computeIfAbsent(ip, k -> {
            Refill refill = Refill.greedy(10, Duration.ofMinutes(1));
            Bandwidth limit = Bandwidth.classic(10, refill);
            return Bucket.builder().addLimit(limit).build();
        });
        return bucket.tryConsumeAndReturnRemaining(1);
    }

    // 2. User API Rate Limit: 60 requests / minute
    public ConsumptionProbe probeUserLimit(String userKey) {
        Bucket bucket = userApiBuckets.computeIfAbsent(userKey, k -> {
            Refill refill = Refill.greedy(60, Duration.ofMinutes(1));
            Bandwidth limit = Bandwidth.classic(60, refill);
            return Bucket.builder().addLimit(limit).build();
        });
        return bucket.tryConsumeAndReturnRemaining(1);
    }

    // 3. Tenant Pipeline Jobs Limit: 10 job creation requests / minute
    public ConsumptionProbe probeTenantJobLimit(String tenantId) {
        Bucket bucket = tenantJobBuckets.computeIfAbsent(tenantId, k -> {
            Refill refill = Refill.greedy(10, Duration.ofMinutes(1));
            Bandwidth limit = Bandwidth.classic(10, refill);
            return Bucket.builder().addLimit(limit).build();
        });
        return bucket.tryConsumeAndReturnRemaining(1);
    }
}
