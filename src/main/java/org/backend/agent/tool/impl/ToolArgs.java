package org.backend.agent.tool.impl;

import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Đọc tham số model sinh ra: sai kiểu hoặc giá trị ngoài danh sách coi như không có, không ném lỗi. */
final class ToolArgs {

    private static final int MAX_TEXT_LENGTH = 100;
    private static final int MAX_ITEMS = 10;

    private ToolArgs() {
    }

    static String text(Map<String, Object> args, String key) {
        Object value = args.get(key);
        if (!(value instanceof String text) || !StringUtils.hasText(text)) {
            return null;
        }
        String trimmed = text.trim();
        return trimmed.length() > MAX_TEXT_LENGTH ? trimmed.substring(0, MAX_TEXT_LENGTH) : trimmed;
    }

    static List<String> texts(Map<String, Object> args, String key) {
        Object value = args.get(key);
        if (value instanceof String) {
            String single = text(args, key);
            return single == null ? List.of() : List.of(single);
        }
        if (!(value instanceof Collection<?> items)) {
            return List.of();
        }
        return items.stream().filter(item -> item instanceof String text && StringUtils.hasText(text))
                .map(item -> ((String) item).trim()).distinct().limit(MAX_ITEMS).toList();
    }

    static String oneOf(Map<String, Object> args, String key, Collection<String> allowed) {
        String value = text(args, key);
        if (value == null) {
            return null;
        }
        String upper = value.toUpperCase(Locale.ROOT);
        return allowed.contains(upper) ? upper : null;
    }

    static List<String> allOf(Map<String, Object> args, String key, Collection<String> allowed) {
        return texts(args, key).stream().map(value -> value.toUpperCase(Locale.ROOT))
                .filter(allowed::contains).distinct().toList();
    }

    /** Chỉ true/"true" mới là bật; giá trị khác coi như không có. */
    static boolean flag(Map<String, Object> args, String key) {
        Object value = args.get(key);
        return Boolean.TRUE.equals(value) || (value instanceof String text && "true".equalsIgnoreCase(text.trim()));
    }

    /** Số âm bị bỏ qua; chuỗi số ("20000000") vẫn đọc được. */
    static Number number(Map<String, Object> args, String key) {
        Object value = args.get(key);
        Number number = null;
        if (value instanceof Number given) {
            number = given;
        } else if (value instanceof String text && StringUtils.hasText(text)) {
            try {
                number = Double.parseDouble(text.trim());
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        return number == null || number.doubleValue() < 0 ? null : number;
    }
}
