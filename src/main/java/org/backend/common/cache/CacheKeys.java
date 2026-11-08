package org.backend.common.cache;

import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.resume.dto.request.ResumeTemplateFilterRequest;
import org.backend.resume.util.ResumePagination;
import org.backend.user.enums.Language;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

public final class CacheKeys {
    private CacheKeys() {
    }

    public static String lookup(String type) {
        return key(type.trim().toUpperCase(Locale.ROOT), language().getTag());
    }

    public static String publicPost(Long id) {
        return key(id, language().getTag(), origin());
    }

    public static String publicPostSearch(PublicPostFilterRequest request) {
        PublicPostFilterRequest filter = request == null ? new PublicPostFilterRequest() : request;
        var page = filter.toPageable();
        return key(page.getPageNumber(), page.getPageSize(), filter.getKeyword(),
                upper(filter.getJobPositionCode()), upper(filter.getExperienceLevelCode()),
                trim(filter.getWorkType()), trim(filter.getJobType()), upper(filter.getCategoryCode()),
                filter.getProvinceCode(), upper(filter.getSkillCode()),
                filter.getJobPositionCodes(), filter.getExperienceLevelCodes(), filter.getWorkTypes(),
                filter.getJobTypes(), filter.getProvinceCodes(), filter.getSkillCodes(), filter.getBenefitCodes(),
                filter.getWardCode(), filter.getCompanyId(), filter.getSalaryMin(), filter.getSalaryMax(),
                upper(filter.getCurrency()), filter.getSalaryMode(), filter.getIncludeNegotiable(),
                filter.getExperienceYears(), filter.getPostedWithinDays(), filter.getFeaturedOnly(), filter.getSort(),
                filter.getCreatedFrom(), filter.getCreatedTo(), filter.getPostedFrom(), filter.getPostedTo(),
                language().getTag(), origin());
    }

    public static String home() {
        return key(language().getTag());
    }

    public static String publicTemplate(Long id) {
        return key(id, origin());
    }

    public static String publicTemplateSearch(ResumeTemplateFilterRequest request) {
        ResumeTemplateFilterRequest filter = request == null ? new ResumeTemplateFilterRequest() : request;
        var page = ResumePagination.pageable(filter, org.springframework.data.domain.Sort.unsorted());
        return key(page.getPageNumber(), page.getPageSize(), ResumePagination.keyword(filter.getKeyword()),
                filter.getCreatedFrom(), filter.getCreatedTo(), origin());
    }

    private static Language language() {
        return Language.fromTag(LocaleContextHolder.getLocale().toLanguageTag());
    }

    private static String origin() {
        // FileUrlResolver uses the request origin when APP_PUBLIC_BASE_URL is not configured.
        try {
            return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        } catch (IllegalStateException exception) {
            return "";
        }
    }

    private static String upper(String value) {
        return value == null ? null : value.trim().toUpperCase(Locale.ROOT);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    // Length prefixes avoid collisions; hashing keeps Redis keys bounded for arbitrary search text.
    private static String key(Object... values) {
        StringBuilder result = new StringBuilder();
        for (Object value : values) {
            if (value == null) {
                result.append("-1:");
            } else {
                String text = value.toString();
                result.append(text.length()).append(':').append(text);
            }
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(result.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
