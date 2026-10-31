package org.backend.support.dto;

import org.backend.support.exception.SupportException;
import java.util.UUID;

public final class SupportInput {
    public static final long MAX_SAFE_INTEGER = 9_007_199_254_740_991L;
    private SupportInput() { }
    public static String text(String value, int max, String name) {
        if (value == null) throw SupportException.badInput(name + " là bắt buộc");
        String normalized = value.strip();
        if (normalized.isBlank() || normalized.length() > max || normalized.indexOf('\0') >= 0)
            throw SupportException.badInput(name + " phải có từ 1 đến " + max + " ký tự");
        return normalized;
    }
    public static UUID command(UUID value) {
        if (value == null) throw SupportException.badInput("commandId là bắt buộc");
        return value;
    }
    public static Long version(Long value) {
        if (value == null || value < 0 || value > MAX_SAFE_INTEGER) throw SupportException.badInput("expectedStateVersion không hợp lệ");
        return value;
    }
    public static long number(String value, boolean zeroAllowed, String name) {
        if (value == null || !value.matches(zeroAllowed ? "0|[1-9][0-9]{0,18}" : "[1-9][0-9]{0,18}"))
            throw SupportException.badInput(name + " phải là chuỗi số nguyên hợp lệ");
        try { return Long.parseLong(value); }
        catch (NumberFormatException ex) { throw SupportException.badInput(name + " vượt giới hạn bigint"); }
    }
    public static void page(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw SupportException.badInput("page phải >= 0 và size phải trong 1..100");
    }
    public static void cursor(String before, String after, int limit) {
        if (before != null && after != null) throw SupportException.badInput("Không dùng beforeSeq và afterSeq cùng lúc");
        if (limit < 1 || limit > 100) throw SupportException.badInput("limit phải trong 1..100");
        if (before != null) number(before, true, "beforeSeq");
        if (after != null) number(after, true, "afterSeq");
    }
}
