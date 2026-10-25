package org.backend.lookup.constant;

public final class LookupTypes {

    public static final String COMPANY_TYPE = "COMPANY_TYPE";
    public static final String COMPANY_ACTIVITY = "COMPANY_ACTIVITY";
    public static final String COMPANY_MARKET = "COMPANY_MARKET";
    public static final String COMPANY_TARGET_CUSTOMER = "COMPANY_TARGET_CUSTOMER";
    public static final String POST_SKILL = "POST_SKILL";
    public static final String POST_BENEFIT = "POST_BENEFIT";
    public static final String POST_JOB_POSITION = "POST_JOB_POSITION";
    public static final String POST_EXPERIENCE_LEVEL = "POST_EXPERIENCE_LEVEL";
    public static final String APPLICATION_REJECTION_REASON = "APPLICATION_REJECTION_REASON";

    // Present in the shared Employer schema; ownership and validation remain with that module.
    public static final String POST_INDUSTRY = "POST_INDUSTRY";
    public static final String POST_LANGUAGE = "POST_LANGUAGE";
    public static final String POST_REQUIRED_DOCUMENT = "POST_REQUIRED_DOCUMENT";
    public static final String POST_WORK_CONDITION = "POST_WORK_CONDITION";
    public static final String POST_WORK_EQUIPMENT = "POST_WORK_EQUIPMENT";

    public static final java.util.Set<String> ALL = java.util.Set.of(COMPANY_TYPE, COMPANY_ACTIVITY,
            COMPANY_MARKET, COMPANY_TARGET_CUSTOMER, POST_SKILL, POST_BENEFIT, POST_JOB_POSITION,
            POST_EXPERIENCE_LEVEL, APPLICATION_REJECTION_REASON, POST_INDUSTRY, POST_LANGUAGE,
            POST_REQUIRED_DOCUMENT, POST_WORK_CONDITION, POST_WORK_EQUIPMENT);

    private static final java.util.Set<String> MANAGED = java.util.Set.of(COMPANY_ACTIVITY, COMPANY_MARKET,
            COMPANY_TARGET_CUSTOMER, POST_SKILL, POST_BENEFIT, POST_JOB_POSITION, POST_EXPERIENCE_LEVEL,
            APPLICATION_REJECTION_REASON);

    public static boolean isManaged(String type) { return MANAGED.contains(type); }
    public static boolean isRequiredCode(String type, String code) {
        return APPLICATION_REJECTION_REASON.equals(type) && "OTHER".equals(code);
    }
    public static String requireKnown(String type) {
        String normalized = type == null ? "" : type.trim().toUpperCase(java.util.Locale.ROOT);
        if (!ALL.contains(normalized)) throw new org.backend.common.exception.BadRequestException(
                org.backend.common.exception.ErrorMessage.LOOKUP_INVALID);
        return normalized;
    }
    public static String requireManaged(String type) {
        String normalized = requireKnown(type);
        if (!isManaged(normalized)) throw new org.backend.common.exception.BadRequestException(
                org.backend.common.exception.ErrorMessage.LOOKUP_PROTECTED);
        return normalized;
    }

    private LookupTypes() {
    }
}
