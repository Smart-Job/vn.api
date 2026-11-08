package org.backend.common.cache;

import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.lookup.service.LookupService;
import org.backend.lookup.service.impl.LookupServiceImpl;
import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.resume.dto.request.ResumeTemplateFilterRequest;
import org.backend.resume.entity.ResumeTemplate;
import org.backend.resume.repository.ResumeTemplateRepository;
import org.backend.resume.repository.ResumeTemplateRevisionRepository;
import org.backend.resume.service.ResumeCatalogService;
import org.backend.resume.service.impl.ResumeCatalogServiceImpl;
import org.backend.file.repository.CommonFileRepository;
import org.backend.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.cache.concurrent.ConcurrentMapCache;
import org.springframework.cache.transaction.TransactionAwareCacheManagerProxy;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.data.redis.serializer.JdkSerializationRedisSerializer;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.dto.response.EmployerPostCompanyResponse;
import org.backend.post.dto.response.EmployerSalaryResponse;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.common.response.PageResponse;
import org.backend.address.dto.response.AddressResponse;
import org.backend.address.dto.response.ProvinceResponse;
import org.backend.resume.dto.response.ResumeTemplateResponse;
import org.backend.resume.dto.response.ResumeTemplateSummaryResponse;

import java.util.List;
import java.util.Locale;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CacheBehaviorTest {
    @AfterEach
    void clearContext() {
        LocaleContextHolder.resetLocaleContext();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void lookupReadsCurrentStateAndSeparatesLanguages() {
        LookupValueRepository repository = mock(LookupValueRepository.class);
        when(repository.findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc("POST_SKILL"))
                .thenReturn(List.of(LookupValue.builder().id(1L).type("POST_SKILL")
                        .code("JAVA").name("Tiếng Việt").nameEn("English").build()));

        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(TestCacheConfig.class);
            context.registerBean(LookupValueRepository.class, () -> repository);
            context.register(LookupServiceImpl.class);
            context.refresh();
            LookupService service = context.getBean(LookupService.class);

            LocaleContextHolder.setLocale(Locale.ENGLISH);
            assertEquals("English", service.getActiveValues("post_skill").getFirst().getName());
            assertEquals("English", service.getActiveValues(" POST_SKILL ").getFirst().getName());
            LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
            assertEquals("Tiếng Việt", service.getActiveValues("post_skill").getFirst().getName());
            when(repository.findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc("POST_SKILL")).thenReturn(List.of());
            org.junit.jupiter.api.Assertions.assertTrue(service.getActiveValues("POST_SKILL").isEmpty(), "Retirement must be visible without a stale cache");
            verify(repository, times(4)).findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc("POST_SKILL");
        }
    }

    @Test
    void publicSearchKeysSeparateFiltersLocaleAndOrigin() {
        var request = new PublicPostFilterRequest();
        request.setKeyword("Java");
        var http = new MockHttpServletRequest("POST", "/api/v1/posts/search");
        http.setServerName("first.example");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(http));
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        Object first = CacheKeys.publicPostSearch(request);

        request.setCreatedFrom(Instant.parse("2026-11-01T00:00:00Z"));
        assertNotEquals(first, CacheKeys.publicPostSearch(request));
        request.setCreatedFrom(null);
        request.setPostedTo(Instant.parse("2026-11-08T00:00:00Z"));
        assertNotEquals(first, CacheKeys.publicPostSearch(request));
        request.setPostedTo(null);

        var template = new ResumeTemplateFilterRequest();
        Object templateKey = CacheKeys.publicTemplateSearch(template);
        template.setCreatedFrom(Instant.parse("2026-11-01T00:00:00Z"));
        assertNotEquals(templateKey, CacheKeys.publicTemplateSearch(template));

        request.setKeyword("Kotlin");
        assertNotEquals(first, CacheKeys.publicPostSearch(request));
        request.setKeyword("Java");
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        assertNotEquals(first, CacheKeys.publicPostSearch(request));
        LocaleContextHolder.setLocale(Locale.ENGLISH);
        http.setServerName("second.example");
        assertNotEquals(first, CacheKeys.publicPostSearch(request));
    }

    @Test
    void evictionWaitsForCommitAndRollbackLeavesEntryIntact() {
        try (var context = new AnnotationConfigApplicationContext(TestCacheConfig.class)) {
            CacheManager manager = context.getBean(CacheManager.class);
            Cache cache = manager.getCache(CacheConfig.PUBLIC_POST_DETAIL);
            assertNotNull(cache);
            cache.put("post", "old");

            TransactionSynchronizationManager.initSynchronization();
            try {
                cache.evict("post");
                assertEquals("old", cache.get("post", String.class));
                // No afterCommit callback is fired on rollback.
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
            assertEquals("old", cache.get("post", String.class));

            TransactionSynchronizationManager.initSynchronization();
            try {
                cache.evict("post");
                assertEquals("old", cache.get("post", String.class));
                TransactionSynchronizationUtils.triggerAfterCommit();
            } finally {
                TransactionSynchronizationManager.clearSynchronization();
            }
            assertNull(cache.get("post"));
        }
    }

    @Test
    void changingTemplateEvictsPublicDetailButAdminReadsRemainUncached() {
        ResumeTemplateRepository repository = mock(ResumeTemplateRepository.class);
        ResumeTemplate template = ResumeTemplate.builder().id(7L).code("basic").name("Basic").active(true).build();
        when(repository.findByIdAndActiveTrue(7L))
                .thenAnswer(invocation -> template.isActive() ? Optional.of(template) : Optional.empty());
        when(repository.findById(7L)).thenReturn(Optional.of(template));

        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(TestCacheConfig.class);
            context.registerBean(ResumeTemplateRepository.class, () -> repository);
            context.registerBean(ResumeTemplateRevisionRepository.class,
                    () -> mock(ResumeTemplateRevisionRepository.class));
            context.registerBean(CommonFileRepository.class, () -> mock(CommonFileRepository.class));
            context.register(ResumeCatalogServiceImpl.class);
            context.refresh();
            ResumeCatalogService service = context.getBean(ResumeCatalogService.class);

            service.getTemplate(false, 7L);
            service.getTemplate(false, 7L);
            verify(repository, times(1)).findByIdAndActiveTrue(7L);
            service.getTemplate(true, 7L);
            service.getTemplate(true, 7L);
            verify(repository, times(2)).findById(7L);

            service.setTemplateActive(7L, false);
            assertThrows(ResourceNotFoundException.class, () -> service.getTemplate(false, 7L));
            verify(repository, times(2)).findByIdAndActiveTrue(7L);
        }
    }

    @Test
    void redisSerializerRoundTripsCachedResponses() {
        var serializer = new JdkSerializationRedisSerializer();
        var lookup = LookupValueResponse.builder().id(1L).code("JAVA").name("Java").build();
        var post = EmployerPostResponse.builder().id(2L)
                .company(EmployerPostCompanyResponse.builder().id(3L).name("Company").build())
                .location(AddressResponse.builder().province(ProvinceResponse.builder().code(1L).build()).build())
                .salary(EmployerSalaryResponse.builder().amount(100).build())
                .skills(List.of(lookup)).build();
        var postPage = new PageImpl<>(List.of(post), PageRequest.of(0, 20), 1);
        var template = ResumeTemplate.builder().id(7L).code("basic").name("Basic").active(true).build();
        var templateDetail = ResumeTemplateResponse.from(template);
        var templatePage = PageResponse.from(new PageImpl<>(
                List.of(ResumeTemplateSummaryResponse.from(template)), PageRequest.of(0, 20), 1));

        assertEquals(post.getId(), ((PageImpl<?>) serializer.deserialize(serializer.serialize(postPage)))
                .getContent().stream().map(EmployerPostResponse.class::cast).findFirst().orElseThrow().getId());
        assertEquals(templateDetail.getId(), ((ResumeTemplateResponse) serializer.deserialize(
                serializer.serialize(templateDetail))).getId());
        assertEquals(templatePage.getTotalItems(), ((PageResponse<?>) serializer.deserialize(
                serializer.serialize(templatePage))).getTotalItems());
        assertEquals(lookup.getName(), ((List<?>) serializer.deserialize(
                serializer.serialize(List.of(lookup)))).stream()
                .map(LookupValueResponse.class::cast).findFirst().orElseThrow().getName());
    }

    @Test
    void cacheFailureFallsBackToRepository() {
        LookupValueRepository repository = mock(LookupValueRepository.class);
        when(repository.findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc("POST_SKILL"))
                .thenReturn(List.of(LookupValue.builder().type("POST_SKILL")
                        .code("JAVA").name("Java").build()));

        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(FailingCacheConfig.class, CacheFailOpenConfig.class);
            context.registerBean(LookupValueRepository.class, () -> repository);
            context.register(LookupServiceImpl.class);
            context.refresh();

            assertEquals("Java", context.getBean(LookupService.class)
                    .getActiveValues("POST_SKILL").getFirst().getName());
            verify(repository, times(1)).findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc("POST_SKILL");
        }
    }

    @Test
    void deferredRedisEvictionFailureDoesNotFailCommittedOperation() {
        Cache backing = mock(Cache.class);
        when(backing.getName()).thenReturn(CacheConfig.PUBLIC_POST_DETAIL);
        doThrow(new IllegalStateException("Redis unavailable")).when(backing).clear();
        CacheManager redis = mock(CacheManager.class);
        when(redis.getCache(CacheConfig.PUBLIC_POST_DETAIL)).thenReturn(backing);
        CacheManager manager = new TransactionAwareCacheManagerProxy(new FailOpenCacheManager(redis));

        TransactionSynchronizationManager.initSynchronization();
        try {
            manager.getCache(CacheConfig.PUBLIC_POST_DETAIL).clear();
            assertDoesNotThrow(TransactionSynchronizationUtils::triggerAfterCommit);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
        verify(backing).clear();
    }

    @Test
    void applicationYamlBindsPerCacheTtlsWithOriginalCacheNames() throws Exception {
        var environment = new StandardEnvironment();
        for (var source : new YamlPropertySourceLoader().load("application",
                new ClassPathResource("application.yml"))) {
            environment.getPropertySources().addFirst(source);
        }
        CacheProperties properties = Binder.get(environment).bind("app.cache", CacheProperties.class).get();
        assertNotNull(properties.getTtl().getPerCacheSeconds().get(CacheConfig.PUBLIC_POST_SEARCH));
        assertNotNull(properties.getTtl().getPerCacheSeconds().get(CacheConfig.PUBLIC_TEMPLATE_DETAIL));
        assertEquals("smartjob:v1:", properties.getRedis().getKeyPrefix());
    }

    @Test
    void productionRedisCacheFallsBackWhenConnectionIsUnavailable() {
        LookupValueRepository repository = mock(LookupValueRepository.class);
        when(repository.findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc("POST_SKILL"))
                .thenReturn(List.of(LookupValue.builder().type("POST_SKILL")
                        .code("JAVA").name("Java").build()));

        try (var context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("unavailableRedis", Map.of(
                    "app.cache.redis.host", "127.0.0.1",
                    "app.cache.redis.port", "1",
                    "app.cache.redis.connect-timeout", "100ms",
                    "app.cache.redis.command-timeout", "100ms")));
            context.register(CacheConfig.class, CacheFailOpenConfig.class);
            context.registerBean(LookupValueRepository.class, () -> repository);
            context.register(LookupServiceImpl.class);
            context.refresh();

            assertEquals("Java", context.getBean(LookupService.class)
                    .getActiveValues("POST_SKILL").getFirst().getName());
            verify(repository).findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc("POST_SKILL");
        }
    }

    @Configuration
    @EnableCaching
    static class TestCacheConfig {
        @Bean
        CacheManager cacheManager() {
            return new TransactionAwareCacheManagerProxy(new ConcurrentMapCacheManager(
                    CacheConfig.LOOKUPS, CacheConfig.PUBLIC_POST_DETAIL,
                    CacheConfig.PUBLIC_TEMPLATE_DETAIL, CacheConfig.PUBLIC_TEMPLATE_SEARCH));
        }
    }

    @Configuration
    @EnableCaching
    static class FailingCacheConfig {
        @Bean
        CacheManager cacheManager() {
            return new CacheManager() {
                @Override
                public Cache getCache(String name) {
                    return new ConcurrentMapCache(name) {
                        @Override
                        public ValueWrapper get(Object key) {
                            throw new IllegalStateException("Redis unavailable");
                        }

                        @Override
                        public void put(Object key, Object value) {
                            throw new IllegalStateException("Redis unavailable");
                        }
                    };
                }

                @Override
                public Collection<String> getCacheNames() {
                    return List.of(CacheConfig.LOOKUPS);
                }
            };
        }
    }
}
