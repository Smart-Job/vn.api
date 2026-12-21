package org.backend.post.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.backend.common.dto.BaseFilter;
import org.backend.common.specification.Condition;
import org.backend.common.specification.Operator;
import org.backend.common.specification.SpecificationUtil;
import org.backend.common.specification.Where;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.entity.EmployerPost;
import org.backend.post.entity.EmployerPostSalary;
import org.backend.post.enums.PostStatus;
import org.backend.post.enums.SalaryMode;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

@Getter
@Setter
public class PublicPostFilterRequest extends BaseFilter<EmployerPost> {

    private static final int MAX_POSTED_WITHIN_DAYS = 365;

    private String keyword;
    private String jobPositionCode;
    private String experienceLevelCode;
    private String workType;
    private String jobType;
    /** Home-screen category, see JobCategoryCatalog. Resolved by the service into job position codes. */
    private String categoryCode;
    private Long provinceCode;
    private String skillCode;

    // Multi-select variants; merged with the single-value fields above (match any).
    private List<String> jobPositionCodes;
    private List<String> experienceLevelCodes;
    private List<String> workTypes;
    private List<String> jobTypes;
    private List<Long> provinceCodes;
    private List<String> skillCodes;
    private List<String> benefitCodes;

    private Long wardCode;
    private Long companyId;

    /** Overlap with the post's salary: FIXED amount or RANGE [min, max] must intersect [salaryMin, salaryMax]. */
    private Integer salaryMin;
    private Integer salaryMax;
    private String currency;
    private SalaryMode salaryMode;
    /** When a salary range or currency is given, also keep NEGOTIABLE posts. */
    private Boolean includeNegotiable;

    /** Candidate's years of experience; the post's [minExperience, maxExperience] must contain it. */
    private Integer experienceYears;
    private Integer postedWithinDays;
    /** Inclusive publication instant; falls back to creation for older posts. */
    @Schema(description = "Inclusive publication timestamp (ISO-8601 with timezone).")
    private Instant postedFrom;
    /** Exclusive publication instant. */
    @Schema(description = "Exclusive publication timestamp (ISO-8601 with timezone).")
    private Instant postedTo;
    private Boolean featuredOnly;
    @Schema(description = "Defaults to active featured posts first, then listing priority and newest publication.")
    private PublicPostSort sort;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private List<String> categoryJobPositionCodes;

    public enum PublicPostSort {
        DEFAULT,
        NEWEST,
        EXPIRING_SOON
    }

    public void applyCategoryJobPositionCodes(List<String> codes) {
        this.categoryJobPositionCodes = codes == null ? null : List.copyOf(codes);
    }

    @Override
    public Specification<EmployerPost> toSpecification() {
        validateRange(postedFrom, postedTo, "postedFrom/postedTo");
        Instant now = Instant.now();
        Condition condition = new Condition()
                .append(new Where("status", PostStatus.ACTIVE))
                .append(new Where("company.verificationStatus", CompanyVerificationStatus.VERIFIED))
                .append(new Where("jobPositionCode", Operator.IN, upperAll(jobPositionCode, jobPositionCodes)))
                .append(new Where("experienceLevelCode", Operator.IN, upperAll(experienceLevelCode, experienceLevelCodes)))
                .append(new Where("workType", Operator.IN, trimAll(workType, workTypes)))
                .append(new Where("jobType", Operator.IN, trimAll(jobType, jobTypes)))
                .append(new Where("jobPositionCode", Operator.IN, categoryJobPositionCodes))
                .append(new Where("location.province.code", Operator.IN, merge(provinceCode, provinceCodes)))
                .append(new Where("location.ward.code", wardCode))
                .append(new Where("company.id", companyId));
        return SpecificationUtil.<EmployerPost>bySearchQuery(condition)
                .and(createdAtSpecification())
                .and(org.backend.post.service.PostPublicationPolicy.openSpecification(now))
                .and(SpecificationUtil.likeIgnoreCase(keyword, "title", "company.name"))
                .and(containsAny("skillCodes", upperAll(skillCode, skillCodes)))
                .and(containsAny("benefitCodes", upperAll(null, benefitCodes)))
                .and(salaryMatches())
                .and(experienceFits())
                .and(postedSince(now))
                .and(postedRange())
                .and(featured(now))
                .and(defaultOrdering(now));
    }

    // skill_codes / benefit_codes are JSON arrays in a TEXT column, so match the quoted code.
    private static Specification<EmployerPost> containsAny(String property, List<String> codes) {
        if (codes.isEmpty()) {
            return null;
        }
        return (root, query, cb) -> cb.or(codes.stream()
                .map(code -> "%\"" + code.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "\"%")
                .map(pattern -> cb.like(root.get(property).as(String.class), pattern, '\\'))
                .toArray(Predicate[]::new));
    }

    private Specification<EmployerPost> salaryMatches() {
        String wantedCurrency = upper(currency);
        boolean byAmount = salaryMin != null || salaryMax != null || wantedCurrency != null;
        if (!byAmount && salaryMode == null) {
            return null;
        }
        return (root, query, cb) -> {
            jakarta.persistence.criteria.Path<EmployerPostSalary> salary = root.get("salary");
            List<Predicate> predicates = new ArrayList<>();
            if (salaryMode != null) {
                predicates.add(cb.equal(salary.get("salaryMode"), salaryMode));
            }
            if (byAmount) {
                List<Predicate> amount = new ArrayList<>();
                if (wantedCurrency != null) {
                    amount.add(cb.equal(cb.upper(salary.get("currency")), wantedCurrency));
                }
                List<Predicate> fixed = new ArrayList<>(List.of(cb.equal(salary.get("salaryMode"), SalaryMode.FIXED)));
                List<Predicate> range = new ArrayList<>(List.of(cb.equal(salary.get("salaryMode"), SalaryMode.RANGE)));
                if (salaryMin != null) {
                    fixed.add(cb.greaterThanOrEqualTo(salary.get("amount"), salaryMin));
                    range.add(cb.greaterThanOrEqualTo(salary.get("max"), salaryMin));
                }
                if (salaryMax != null) {
                    fixed.add(cb.lessThanOrEqualTo(salary.get("amount"), salaryMax));
                    range.add(cb.lessThanOrEqualTo(salary.get("min"), salaryMax));
                }
                amount.add(cb.or(cb.and(fixed.toArray(Predicate[]::new)), cb.and(range.toArray(Predicate[]::new))));
                Predicate matched = cb.and(amount.toArray(Predicate[]::new));
                predicates.add(Boolean.TRUE.equals(includeNegotiable)
                        ? cb.or(cb.equal(salary.get("salaryMode"), SalaryMode.NEGOTIABLE), matched)
                        : matched);
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Specification<EmployerPost> experienceFits() {
        if (experienceYears == null || experienceYears < 0) {
            return null;
        }
        return (root, query, cb) -> cb.and(
                cb.or(cb.isNull(root.get("minExperience")), cb.lessThanOrEqualTo(root.get("minExperience"), experienceYears)),
                cb.or(cb.isNull(root.get("maxExperience")), cb.greaterThanOrEqualTo(root.get("maxExperience"), experienceYears)));
    }

    // Posts without an activeDate went live on creation.
    private Specification<EmployerPost> postedSince(Instant now) {
        if (postedWithinDays == null || postedWithinDays < 1) {
            return null;
        }
        Instant since = now.minus(Duration.ofDays(Math.min(postedWithinDays, MAX_POSTED_WITHIN_DAYS)));
        return (root, query, cb) -> cb.greaterThanOrEqualTo(
                cb.coalesce(root.<Instant>get("activeDate"), root.<Instant>get(CREATED_AT)), since);
    }

    private Specification<EmployerPost> postedRange() {
        if (postedFrom == null && postedTo == null) return null;
        return (root, query, cb) -> {
            var postedAt = cb.coalesce(root.<Instant>get("activeDate"), root.<Instant>get(CREATED_AT));
            if (postedFrom == null) return cb.lessThan(postedAt, postedTo);
            if (postedTo == null) return cb.greaterThanOrEqualTo(postedAt, postedFrom);
            return cb.and(cb.greaterThanOrEqualTo(postedAt, postedFrom), cb.lessThan(postedAt, postedTo));
        };
    }

    private Specification<EmployerPost> featured(Instant now) {
        if (!Boolean.TRUE.equals(featuredOnly)) {
            return null;
        }
        return (root, query, cb) -> cb.greaterThan(root.get("featuredUntil"), now);
    }

    private Specification<EmployerPost> defaultOrdering(Instant now) {
        if (sort != null && sort != PublicPostSort.DEFAULT) {
            return null;
        }
        return (root, query, cb) -> {
            if (query != null && query.getResultType() != Long.class && query.getResultType() != long.class) {
                var featuredFirst = cb.<Integer>selectCase()
                        .when(cb.greaterThan(root.<Instant>get("featuredUntil"), now), 0)
                        .otherwise(1);
                query.orderBy(cb.asc(featuredFirst), cb.desc(root.get("listingPriority")),
                        cb.desc(root.get("activeDate")), cb.desc(root.get(ID)));
            }
            return cb.conjunction();
        };
    }

    @Override
    protected Sort sort() {
        return switch (sort == null ? PublicPostSort.DEFAULT : sort) {
            case NEWEST -> Sort.by(Sort.Direction.DESC, "activeDate", ID);
            case EXPIRING_SOON -> Sort.by(Sort.Order.asc("expireDate"), Sort.Order.desc(ID));
            // The specification applies the time-dependent featured ordering before pagination.
            case DEFAULT -> Sort.unsorted();
        };
    }

    private static String upper(String code) {
        return code == null || code.isBlank() ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    private static String trim(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static List<String> upperAll(String single, Collection<String> values) {
        return merge(upper(single), values == null ? null : values.stream().map(PublicPostFilterRequest::upper).toList());
    }

    private static List<String> trimAll(String single, Collection<String> values) {
        return merge(trim(single), values == null ? null : values.stream().map(PublicPostFilterRequest::trim).toList());
    }

    private static <T> List<T> merge(T single, Collection<T> values) {
        Set<T> merged = new LinkedHashSet<>();
        if (single != null) {
            merged.add(single);
        }
        if (values != null) {
            values.stream().filter(Objects::nonNull).forEach(merged::add);
        }
        return List.copyOf(merged);
    }
}
