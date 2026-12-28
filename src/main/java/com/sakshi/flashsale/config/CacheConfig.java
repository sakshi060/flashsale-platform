package com.sakshi.flashsale.config;

import java.time.Duration;

import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;

// Own config class (not on the main class), so @WebMvcTest slices don't try to start caching
@Configuration
@EnableCaching
public class CacheConfig implements CachingConfigurer {

    public static final String PRODUCTS = "products";
    public static final String LIVE_SALES = "liveSales";

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        // Pass our classloader: with DevTools, the default one gives "ProductDTO cannot be cast to ProductDTO"
        RedisCacheConfiguration defaults = RedisCacheConfiguration.defaultCacheConfig(getClass().getClassLoader())
                .entryTtl(Duration.ofMinutes(10))       // every entry expires, even if an evict is forgotten
                .disableCachingNullValues();

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaults)
                .withCacheConfiguration(PRODUCTS, defaults)                                     // created at start-up, so metrics see it
                .withCacheConfiguration(LIVE_SALES, defaults.entryTtl(Duration.ofSeconds(5)))   // shows stock, keep it fresh
                .enableStatistics()                                                              // hits and misses for cache_gets_total
                .build();
    }

    // Redis down must not mean app down: log the error and let the method read the database
    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}