package org.backend.lookup.service;

import org.backend.common.exception.BadRequestException;
import org.backend.common.exception.ErrorMessage;
import org.backend.lookup.repository.LookupValueRepository;
import java.util.*;
import java.util.stream.Collectors;

/** Retain an inactive reference only in the same field of the same existing record. */
public final class LookupReferences {
    private LookupReferences() {}

    public static void validate(LookupValueRepository values, String type, Collection<String> selected,
                                Collection<String> retained, ErrorMessage error) {
        if (selected.isEmpty()) return;
        Set<String> previous = retained == null ? Set.of() : new HashSet<>(retained);
        Set<String> valid = values.findForSelection(type, selected).stream()
                .filter(v -> v.isActive() || previous.contains(v.getCode()))
                .map(org.backend.lookup.entity.LookupValue::getCode).collect(Collectors.toSet());
        if (!valid.containsAll(selected)) throw new BadRequestException(error);
    }

    public static List<String> single(String value) { return value == null ? List.of() : List.of(value); }
}
