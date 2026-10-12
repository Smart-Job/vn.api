package org.backend.common.specification;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;

public final class SpecificationUtil {

    private SpecificationUtil() {
    }

    /**
     * Where có value null, chuỗi rỗng hoặc collection rỗng bị bỏ qua. property hỗ trợ đường dẫn "post.company.id".
     */
    public static <T> Specification<T> bySearchQuery(Condition condition) {
        return (root, query, cb) -> cb.and(condition.getWhereList().stream()
                .filter(where -> hasValue(where.getValue()))
                .map(where -> toPredicate(where, cb, path(root, where.getProperty())))
                .toArray(Predicate[]::new));
    }

    public static <T> Specification<T> likeIgnoreCase(String keyword, String... properties) {
        if (!StringUtils.hasText(keyword)) {
            return null;
        }
        String pattern = "%" + keyword.trim().toLowerCase(Locale.ROOT) + "%";
        return (root, query, cb) -> cb.or(Arrays.stream(properties)
                .map(property -> cb.like(cb.lower(path(root, property).as(String.class)), pattern))
                .toArray(Predicate[]::new));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Predicate toPredicate(Where where, CriteriaBuilder cb, Path path) {
        Object value = where.getValue();
        return switch (where.getOperator()) {
            case EQUAL -> cb.equal(path, value);
            case IN -> path.in((Collection<?>) value);
            case GREATER_THAN -> cb.greaterThan(path, (Comparable) value);
            case GREATER_THAN_OR_EQUAL -> cb.greaterThanOrEqualTo(path, (Comparable) value);
            case LESS_THAN -> cb.lessThan(path, (Comparable) value);
            case LESS_THAN_OR_EQUAL -> cb.lessThanOrEqualTo(path, (Comparable) value);
            case LIKE_IGNORE_CASE -> cb.like(cb.lower(path.as(String.class)),
                    "%" + value.toString().trim().toLowerCase(Locale.ROOT) + "%");
        };
    }

    private static Path<?> path(Root<?> root, String property) {
        Path<?> path = root;
        for (String part : property.split("\\.")) {
            path = path.get(part);
        }
        return path;
    }

    private static boolean hasValue(Object value) {
        if (value instanceof String text) return StringUtils.hasText(text);
        if (value instanceof Collection<?> collection) return !collection.isEmpty();
        return value != null;
    }
}
