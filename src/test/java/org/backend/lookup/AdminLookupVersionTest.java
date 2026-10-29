package org.backend.lookup;

import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.service.AdminLookupVersion;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

class AdminLookupVersionTest {
    @Test void identicalPersistedStateHasStableJavascriptSafeToken() {
        long token = AdminLookupVersion.from(value());
        assertEquals(token, AdminLookupVersion.from(value()));
        assertTrue(token >= 0 && token <= 4503599627370495L);
    }

    @Test void businessChangesInvalidateTokenEvenWithoutTimestampUpdate() {
        long token = AdminLookupVersion.from(value());
        List<Consumer<LookupValue>> changes = List.of(
                v -> v.setId(8L), v -> v.setType("POST_BENEFIT"), v -> v.setCode("OTHER"),
                v -> v.setName("Changed"), v -> v.setNameEn("Changed English"),
                v -> v.setDescription("Changed description"), v -> v.setDescriptionEn("Changed English description"),
                v -> v.setActive(false), v -> v.setDisplayOrder(3),
                v -> v.setLastModifiedAt(v.getLastModifiedAt().plusNanos(1000)),
                v -> v.setLastModifiedBy("another actor"));
        for (Consumer<LookupValue> change : changes) {
            LookupValue current = value();
            change.accept(current);
            assertNotEquals(token, AdminLookupVersion.from(current));
        }
    }

    @Test void nullAndDelimitedTextCannotProduceTheSameCanonicalState() {
        LookupValue first = value(), second = value();
        first.setName("A|B"); first.setNameEn("C");
        second.setName("A"); second.setNameEn("B|C");
        assertNotEquals(AdminLookupVersion.from(first), AdminLookupVersion.from(second));
        first.setDescription(null); second.setDescription("");
        first.setName(second.getName()); first.setNameEn(second.getNameEn());
        assertNotEquals(AdminLookupVersion.from(first), AdminLookupVersion.from(second));
    }

    private LookupValue value() {
        LookupValue value = LookupValue.builder().id(7L).type("POST_SKILL").code("JAVA")
                .name("Java").nameEn("Java English").description("Description")
                .descriptionEn("English description").active(true).displayOrder(1).build();
        value.setLastModifiedAt(Instant.parse("2026-10-24T01:02:03.123456Z"));
        value.setLastModifiedBy("owner");
        return value;
    }
}
