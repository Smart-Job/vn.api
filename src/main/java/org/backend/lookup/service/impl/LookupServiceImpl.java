package org.backend.lookup.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.lookup.service.LookupService;
import org.backend.common.cache.CacheConfig;
import org.springframework.cache.annotation.Cacheable;
import org.backend.user.enums.Language;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class LookupServiceImpl implements LookupService {

    private final LookupValueRepository lookupValueRepository;

    @Override
    @Transactional(readOnly = true)
    @Cacheable(cacheNames = CacheConfig.LOOKUPS,
            key = "T(org.backend.common.cache.CacheKeys).lookup(#p0)")
    public List<LookupValueResponse> getActiveValues(String type) {
        Language language = Language.fromTag(LocaleContextHolder.getLocale().toLanguageTag());
        return lookupValueRepository.findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc(normalizeType(type))
                .stream()
                .map(lookupValue -> LookupValueResponse.from(lookupValue, language))
                .toList();
    }

    private String normalizeType(String type) {
        return type.trim().toUpperCase(Locale.ROOT);
    }
}
