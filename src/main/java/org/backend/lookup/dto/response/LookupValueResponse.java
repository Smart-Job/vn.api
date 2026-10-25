package org.backend.lookup.dto.response;

import lombok.Builder;
import lombok.Getter;
import org.backend.lookup.entity.LookupValue;
import org.backend.user.enums.Language;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.util.StringUtils;

@Getter
@Builder
public class LookupValueResponse implements java.io.Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;
    private String type;
    private String code;
    private String name;
    private String description;
    private Integer displayOrder;
    private boolean active;

    public static LookupValueResponse from(LookupValue lookupValue) {
        return from(lookupValue, currentLanguage());
    }

    public static LookupValueResponse from(LookupValue lookupValue, Language language) {
        if (lookupValue == null) {
            return null;
        }

        return LookupValueResponse.builder()
                .id(lookupValue.getId())
                .type(lookupValue.getType())
                .code(lookupValue.getCode())
                .name(resolveName(lookupValue, language))
                .description(resolveDescription(lookupValue, language))
                .displayOrder(lookupValue.getDisplayOrder())
                .active(lookupValue.isActive())
                .build();
    }

    private static Language currentLanguage() {
        return Language.fromTag(LocaleContextHolder.getLocale().toLanguageTag());
    }

    private static String resolveName(LookupValue lookupValue, Language language) {
        if (language == Language.EN) {
            return firstText(lookupValue.getNameEn(), lookupValue.getName());
        }

        return firstText(lookupValue.getName(), lookupValue.getNameEn());
    }

    private static String resolveDescription(LookupValue lookupValue, Language language) {
        if (language == Language.EN) {
            return firstText(lookupValue.getDescriptionEn(), lookupValue.getDescription());
        }

        return firstText(lookupValue.getDescription(), lookupValue.getDescriptionEn());
    }

    private static String firstText(String preferred, String fallback) {
        return StringUtils.hasText(preferred) ? preferred : fallback;
    }
}
