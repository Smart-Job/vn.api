package org.backend.common.cache;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import java.util.Collection;
import java.util.concurrent.Callable;

/** Keeps Redis failures outside the business path, including operations deferred until commit. */
@Slf4j
final class FailOpenCacheManager implements CacheManager {
    private final CacheManager delegate;

    FailOpenCacheManager(CacheManager delegate) {
        this.delegate = delegate;
    }

    @Override
    public Cache getCache(String name) {
        Cache cache = delegate.getCache(name);
        return cache == null ? null : new FailOpenCache(cache);
    }

    @Override
    public Collection<String> getCacheNames() {
        return delegate.getCacheNames();
    }

    private static final class FailOpenCache implements Cache {
        private final Cache delegate;

        private FailOpenCache(Cache delegate) {
            this.delegate = delegate;
        }

        @Override
        public String getName() {
            return delegate.getName();
        }

        @Override
        public Object getNativeCache() {
            return delegate.getNativeCache();
        }

        @Override
        public ValueWrapper get(Object key) {
            try {
                return delegate.get(key);
            } catch (RuntimeException exception) {
                warn("GET", key, exception);
                return null;
            }
        }

        @Override
        public <T> T get(Object key, Class<T> type) {
            try {
                return delegate.get(key, type);
            } catch (RuntimeException exception) {
                warn("GET", key, exception);
                return null;
            }
        }

        @Override
        public <T> T get(Object key, Callable<T> valueLoader) {
            try {
                return delegate.get(key, valueLoader);
            } catch (ValueRetrievalException exception) {
                throw exception;
            } catch (RuntimeException exception) {
                warn("GET", key, exception);
                try {
                    return valueLoader.call();
                } catch (Exception sourceError) {
                    throw new ValueRetrievalException(key, valueLoader, sourceError);
                }
            }
        }

        @Override
        public void put(Object key, Object value) {
            try {
                delegate.put(key, value);
            } catch (RuntimeException exception) {
                warn("PUT", key, exception);
            }
        }

        @Override
        public ValueWrapper putIfAbsent(Object key, Object value) {
            try {
                return delegate.putIfAbsent(key, value);
            } catch (RuntimeException exception) {
                warn("PUT_IF_ABSENT", key, exception);
                return null;
            }
        }

        @Override
        public void evict(Object key) {
            try {
                delegate.evict(key);
            } catch (RuntimeException exception) {
                warn("EVICT", key, exception);
            }
        }

        @Override
        public boolean evictIfPresent(Object key) {
            try {
                return delegate.evictIfPresent(key);
            } catch (RuntimeException exception) {
                warn("EVICT", key, exception);
                return false;
            }
        }

        @Override
        public void clear() {
            try {
                delegate.clear();
            } catch (RuntimeException exception) {
                warn("CLEAR", null, exception);
            }
        }

        @Override
        public boolean invalidate() {
            try {
                return delegate.invalidate();
            } catch (RuntimeException exception) {
                warn("CLEAR", null, exception);
                return false;
            }
        }

        private void warn(String operation, Object key, RuntimeException exception) {
            log.warn("Redis cache {} failed; continuing with source: cache={}, key={}, error={}",
                    operation, getName(), key, exception.toString());
        }
    }
}
