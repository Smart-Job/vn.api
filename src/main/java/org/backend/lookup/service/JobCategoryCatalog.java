package org.backend.lookup.service;

import lombok.RequiredArgsConstructor;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.user.enums.Language;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Job categories ("ngành nghề") are not a lookup type of their own: POST_JOB_POSITION values carry
 * their category in description/description_en. A category code is the slug of the English name,
 * e.g. "Information Technology" -> INFORMATION_TECHNOLOGY.
 */
@Component
@RequiredArgsConstructor
public class JobCategoryCatalog {

    private final LookupValueRepository lookupValueRepository;

    public List<JobCategory> categories() {
        boolean english = Language.fromTag(LocaleContextHolder.getLocale().toLanguageTag()) == Language.EN;
        Map<String, JobCategory> byCode = new LinkedHashMap<>();
        for (LookupValue position : lookupValueRepository
                .findByTypeAndActiveTrueOrderByDisplayOrderAscNameAsc(LookupTypes.POST_JOB_POSITION)) {
            String code = categoryCode(position);
            if (code == null) {
                continue;
            }
            String name = english
                    ? firstText(position.getDescriptionEn(), position.getDescription())
                    : firstText(position.getDescription(), position.getDescriptionEn());
            byCode.computeIfAbsent(code, key -> new JobCategory(key, name, new ArrayList<>()))
                    .jobPositionCodes().add(position.getCode().toUpperCase(Locale.ROOT));
        }
        return List.copyOf(byCode.values());
    }

    /** Job position codes of a category; empty when the category is unknown. */
    public List<String> jobPositionCodes(String categoryCode) {
        if (!StringUtils.hasText(categoryCode)) {
            return List.of();
        }
        String normalized = categoryCode.trim().toUpperCase(Locale.ROOT);
        return categories().stream()
                .filter(category -> category.code().equals(normalized))
                .findFirst()
                .map(JobCategory::jobPositionCodes)
                .orElse(List.of());
    }

    static String categoryCode(LookupValue position) {
        String source = firstText(position.getDescriptionEn(), position.getDescription());
        return source == null ? null : slug(source);
    }

    static String slug(String text) {
        String ascii = Normalizer.normalize(text.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        String slug = ascii.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        return slug.isEmpty() ? null : slug;
    }

    private static String firstText(String first, String second) {
        if (StringUtils.hasText(first)) {
            return first.trim();
        }
        return StringUtils.hasText(second) ? second.trim() : null;
    }

    public record JobCategory(String code, String name, List<String> jobPositionCodes) {
    }
}
