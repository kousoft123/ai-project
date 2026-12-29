package com.kous.ai.ingestion;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CacheMonitoringService {

    private final CacheManager cacheManager;

    public void printCacheStats() {

        cacheManager.getCacheNames().forEach(name -> {

            var cache = cacheManager.getCache(name);

            System.out.println("Cache: " + name);

            if (cache != null) {
                System.out.println(
                    "Cache implementation: " +
                    cache.getNativeCache()
                );
            }
        });
    }
}