package com.erdem.triage.config;

import com.erdem.triage.ai.AnthropicAnalyzer;
import java.time.Duration;
import org.springframework.boot.autoconfigure.cache.RedisCacheManagerBuilderCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

@Configuration
public class CacheConfig {

    /** Store LLM analyses as JSON with a configurable TTL. */
    @Bean
    RedisCacheManagerBuilderCustomizer cacheCustomizer(
            @Value("${triage.cache.ttl}") Duration ttl) {
        return builder -> builder.withCacheConfiguration(
                AnthropicAnalyzer.CACHE_NAME,
                RedisCacheConfiguration.defaultCacheConfig()
                        .entryTtl(ttl)
                        .disableCachingNullValues()
                        .serializeValuesWith(SerializationPair.fromSerializer(
                                new GenericJackson2JsonRedisSerializer())));
    }
}
