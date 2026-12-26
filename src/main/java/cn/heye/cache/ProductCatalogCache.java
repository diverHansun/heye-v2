package cn.heye.cache;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Supplier;

/** 仅缓存公开目录和批次档案，订单、联系方式、实时扣库存均不走缓存。 */
@Component
public class ProductCatalogCache {
    private final Logger log = LoggerFactory.getLogger(getClass());
    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final boolean enabled;
    private final LongAdder hits = new LongAdder(), misses = new LongAdder();
    private volatile long retryAt;
    private volatile boolean online;
    private volatile String generation = UUID.randomUUID().toString();

    public ProductCatalogCache(
            StringRedisTemplate redis,
            ObjectMapper json,
            @Value("${heye.cache.enabled}") boolean enabled) {
        this.redis = redis;
        this.json = json;
        this.enabled = enabled;
    }

    public record Changed() {}

    // 单实例版本号在事务提交后更新。即使断网期间有写入，恢复连接也不会读到旧代数据。
    @TransactionalEventListener
    public void invalidate(Changed event) {
        generation = UUID.randomUUID().toString();
    }

    public <T> T read(String suffix, Class<T> type, Supplier<T> query) {
        if (!enabled || System.currentTimeMillis() < retryAt) return query.get();
        String key = "heye:" + generation + ":" + suffix;
        try {
            String raw = redis.opsForValue().get(key);
            online = true;
            if (raw != null) {
                T result = json.readValue(raw, type);
                hits.increment();
                return result;
            }
        } catch (Exception e) {
            unavailable(e);
            return query.get();
        }
        misses.increment();
        T fresh = query.get();
        try {
            redis.opsForValue().set(key, json.writeValueAsString(fresh), Duration.ofMinutes(5));
        } catch (Exception e) {
            unavailable(e);
        }
        return fresh;
    }

    private void unavailable(Exception e) {
        online = false;
        retryAt = System.currentTimeMillis() + 15000;
        log.warn("Redis 暂不可用，直接查询 SQLite，15 秒后重试 ({})", e.getClass().getSimpleName());
    }

    public long getHits() {
        return hits.sum();
    }

    public long getMisses() {
        return misses.sum();
    }

    public String getStatus() {
        if (!enabled) return "已关闭";
        return online ? "已连接" : retryAt == 0 ? "等待查询" : "已回退至 SQLite";
    }
}
