package com.nexus.service;

import com.nexus.exception.TooManyRequestsException;
import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RateLimitService {

    private static final int CAPACITY = 5;
    private static final int REFILL_TOKENS = 5;
    private static final long REFILL_PERIOD_MILLIS = 60_000L;
    private static final String DEFAULT_USER_ID = "anonymous";
    private static final String RATE_LIMIT_SCRIPT = """
            local key = KEYS[1]
            local capacity = tonumber(ARGV[1])
            local refill_tokens = tonumber(ARGV[2])
            local refill_period_ms = tonumber(ARGV[3])
            local now = tonumber(ARGV[4])
            
            local values = redis.call('HMGET', key, 'tokens', 'timestamp')
            local tokens = tonumber(values[1])
            local timestamp = tonumber(values[2])
            
            if tokens == nil then
              tokens = capacity
              timestamp = now
            end
            
            local elapsed = math.max(0, now - timestamp)
            local refill = (elapsed / refill_period_ms) * refill_tokens
            tokens = math.min(capacity, tokens + refill)
            
            local allowed = 0
            if tokens >= 1 then
              tokens = tokens - 1
              allowed = 1
            end
            
            redis.call('HSET', key, 'tokens', tokens, 'timestamp', now)
            redis.call('PEXPIRE', key, refill_period_ms * 2)
            return allowed
            """;

    private final StringRedisTemplate stringRedisTemplate;
    private final DefaultRedisScript<Long> rateLimitRedisScript;

    public RateLimitService(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.rateLimitRedisScript = new DefaultRedisScript<>();
        this.rateLimitRedisScript.setScriptText(RATE_LIMIT_SCRIPT);
        this.rateLimitRedisScript.setResultType(Long.class);
    }

    public void checkTaskCreationAllowed(String userId) {
        String normalizedUserId = normalizeUserId(userId);
        String key = "rate_limit:{" + normalizedUserId + "}";

        Long allowed = stringRedisTemplate.execute(
                rateLimitRedisScript,
                List.of(key),
                String.valueOf(CAPACITY),
                String.valueOf(REFILL_TOKENS),
                String.valueOf(REFILL_PERIOD_MILLIS),
                String.valueOf(System.currentTimeMillis())
        );

        if (allowed == null || allowed == 0L) {
            throw new TooManyRequestsException("请求过于频繁，请1分钟后重试");
        }
    }

    private String normalizeUserId(String userId) {
        if (userId == null || userId.isBlank()) {
            return DEFAULT_USER_ID;
        }
        return userId.trim();
    }
}
