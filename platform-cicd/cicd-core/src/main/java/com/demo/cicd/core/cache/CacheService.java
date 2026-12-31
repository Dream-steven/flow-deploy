package com.demo.cicd.core.cache;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.function.Supplier;

/**
 * 轻量 Redis 缓存（基于 Redisson RBucket&lt;String&gt; + JSON 字符串）。
 *
 * <p>用于读多写少、允许秒级延迟的查询（环境/配置字典、统计看板、列表页等）。
 * key 统一带 {@code cicd:cache:} 前缀，写操作后按前缀失效。
 *
 * <p>value 以 JSON 字符串存储（不依赖 Redisson 的 JsonJacksonCodec，规避其
 * default-typing 对 {@code Map<String,Object>} 中 LocalDateTime 的序列化失败）。
 */
@Service
public class CacheService {

    private static final Logger log = LoggerFactory.getLogger(CacheService.class);

    private static final String PREFIX = "cicd:cache:";

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private final RedissonClient redisson;

    public CacheService(RedissonClient redisson) {
        this.redisson = redisson;
    }

    public <T> T get(String key, TypeReference<T> typeRef) {
        try {
            RBucket<String> bucket = redisson.getBucket(PREFIX + key, StringCodec.INSTANCE);
            String json = bucket.get();
            if (json == null) {
                return null;
            }
            return MAPPER.readValue(json, typeRef);
        } catch (Exception e) {
            log.warn("读取缓存失败 key={}", key, e);
            evict(key);
            return null;
        }
    }

    public <T> T get(String key, Class<T> type) {
        try {
            RBucket<String> bucket = redisson.getBucket(PREFIX + key, StringCodec.INSTANCE);
            String json = bucket.get();
            if (json == null) {
                return null;
            }
            return MAPPER.readValue(json, type);
        } catch (Exception e) {
            log.warn("读取缓存失败 key={}", key, e);
            evict(key);
            return null;
        }
    }

    public void set(String key, Object value, Duration ttl) {
        try {
            String json = MAPPER.writeValueAsString(value);
            RBucket<String> bucket = redisson.getBucket(PREFIX + key, StringCodec.INSTANCE);
            bucket.set(json, ttl);
        } catch (Exception e) {
            // 序列化失败不阻断主流程，仅记录日志并放弃缓存
            log.warn("写入缓存失败 key={}", key, e);
        }
    }

    public void evict(String key) {
        try {
            redisson.getBucket(PREFIX + key, StringCodec.INSTANCE).delete();
        } catch (Exception e) {
            log.warn("删除缓存失败 key={}", key, e);
        }
    }

    /** 按 key 前缀失效（如 "env:"、"svc:"）。 */
    public void evictByPrefix(String prefix) {
        try {
            for (String k : redisson.getKeys().getKeysByPattern(PREFIX + prefix + "*")) {
                redisson.getBucket(k, StringCodec.INSTANCE).delete();
            }
        } catch (Exception e) {
            log.warn("按前缀删除缓存失败 prefix={}", prefix, e);
        }
    }

    /** 命中直接返回，未命中则执行 loader 并回填。 */
    public <T> T getOrCompute(String key, TypeReference<T> typeRef, Duration ttl, Supplier<T> loader) {
        T cached = get(key, typeRef);
        if (cached != null) {
            return cached;
        }
        T value = loader.get();
        if (value != null) {
            set(key, value, ttl);
        }
        return value;
    }
}
