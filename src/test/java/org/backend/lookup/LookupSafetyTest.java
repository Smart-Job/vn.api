package org.backend.lookup;

import org.backend.audit.AdminAuditService;
import org.backend.common.exception.*;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.dto.request.*;
import org.backend.lookup.entity.LookupValue;
import org.backend.lookup.repository.LookupValueRepository;
import org.backend.lookup.service.*;
import org.backend.role.service.AdminAccessPolicy;
import org.backend.user.entity.User;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class LookupSafetyTest {
    private final LookupValueRepository values = mock(LookupValueRepository.class);
    private final AdminAccessPolicy access = mock(AdminAccessPolicy.class);
    private final AdminAuditService audit = mock(AdminAuditService.class);
    private final jakarta.persistence.EntityManager entities = mock(jakarta.persistence.EntityManager.class);
    private final AdminLookupService service = new AdminLookupService(values, access, audit, entities);

    @Test void retiredReferencesCanOnlyBeRetainedInTheirExistingField() {
        LookupValue retired = LookupValue.builder().type("POST_SKILL").code("OLD").active(false).build();
        when(values.findForSelection(eq("POST_SKILL"), any())).thenReturn(List.of(retired));
        assertDoesNotThrow(() -> validate(List.of("OLD"), List.of("OLD")));
        assertThrows(BadRequestException.class, () -> validate(List.of("OLD"), List.of()));
        assertThrows(BadRequestException.class, () -> validate(List.of("OLD"), List.of("DIFFERENT")));
        assertThrows(BadRequestException.class, () -> validate(List.of("UNKNOWN"), List.of("UNKNOWN")));
    }

    private void validate(List<String> selected, List<String> retained) {
        LookupReferences.validate(values, "POST_SKILL", selected, retained, ErrorMessage.LOOKUP_INVALID);
    }

    @Test void staleWriteCannotMutateOrAudit() {
        LookupValue v = LookupValue.builder().id(1L).type("POST_SKILL").code("JAVA").name("Java").build();
        when(values.findForUpdate(1L)).thenReturn(Optional.of(v));
        UpdateLookupRequest r = new UpdateLookupRequest(); r.setExpectedVersion(AdminLookupVersion.from(v) ^ 1L);
        assertThrows(ConflictException.class, () -> service.update(1L, r));
        assertEquals("Java", v.getName()); verify(values, never()).saveAndFlush(any()); verifyNoInteractions(audit);
    }

    @Test void systemCatalogAndRequiredOtherReasonAreProtected() {
        for (String type : List.of("POST_INDUSTRY", "POST_LANGUAGE", "POST_REQUIRED_DOCUMENT", "POST_WORK_CONDITION", "POST_WORK_EQUIPMENT")) {
            assertEquals(type, LookupTypes.requireKnown(type));
            assertFalse(LookupTypes.isManaged(type));
            assertThrows(BadRequestException.class, () -> LookupTypes.requireManaged(type));
        }
        assertFalse(LookupTypes.isManaged("COMPANY_TYPE"));
        assertThrows(BadRequestException.class, () -> LookupTypes.requireManaged("COMPANY_TYPE"));
        assertThrows(BadRequestException.class, () -> LookupTypes.requireManaged("PROVINCE"));
        LookupValue required = LookupValue.builder().id(1L)
                .type("APPLICATION_REJECTION_REASON").code("OTHER").active(true).build();
        when(values.findForUpdate(1L)).thenReturn(Optional.of(required));
        LookupStatusRequest r = new LookupStatusRequest();r.setExpectedVersion(AdminLookupVersion.from(required));r.setActive(false);r.setReason("Retire");
        assertThrows(BadRequestException.class, () -> service.status(1L, r));
        verify(values, never()).saveAndFlush(any()); verifyNoInteractions(audit);
    }

    @Test void duplicateIdentifierCannotBeReusedEvenWhenRetiredOrSoftDeleted() {
        when(values.identifierExists("POST_SKILL", "JAVA")).thenReturn(true);
        CreateLookupRequest r = new CreateLookupRequest();r.setType("post_skill");r.setCode("java");
        assertThrows(ConflictException.class, () -> service.create(r));
        verify(values, never()).saveAndFlush(any()); verifyNoInteractions(audit);
    }

    @Test void directServiceCallStillRequiresManagePermission() {
        doThrow(new ForbiddenException("Denied")).when(access).beginMutation(any());
        assertThrows(ForbiddenException.class, () -> service.create(new CreateLookupRequest()));
        verifyNoInteractions(values, audit);
    }

    @Test void createAuditsEmptyBeforeStateRatherThanNull() {
        User actor = User.builder().id(5L).build();when(access.beginMutation(any())).thenReturn(actor);
        when(values.saveAndFlush(any())).thenAnswer(inv -> {
            LookupValue v = inv.getArgument(0); v.setId(10L); return v;
        });
        CreateLookupRequest r = new CreateLookupRequest();r.setType("POST_SKILL");r.setCode("JAVA");
        r.setName("Java");r.setDisplayOrder(1);
        assertEquals("JAVA", service.create(r).code());
        verify(audit).record(eq(actor), eq("LOOKUP_CREATE"), eq("LOOKUP"), eq(10L), eq(Map.of()), anyMap());
    }

    @Test void updateKeepsIdentifierAndAuditsBilingualFieldsAndOrdering() {
        User actor = User.builder().id(5L).build();when(access.beginMutation(any())).thenReturn(actor);
        LookupValue v = LookupValue.builder().id(1L).type("POST_SKILL").code("JAVA").name("Java").active(false).build();
        when(values.findForUpdate(1L)).thenReturn(Optional.of(v));
        long beforeVersion = AdminLookupVersion.from(v);
        UpdateLookupRequest r = new UpdateLookupRequest();r.setExpectedVersion(beforeVersion);r.setName(" Java mới ");
        r.setNameEn("New Java");r.setDisplayOrder(7);
        var response = service.update(1L, r);
        assertEquals("JAVA", response.code());assertEquals("Java mới", response.name());
        assertFalse(response.active());assertEquals(7, response.displayOrder());
        assertNotEquals(beforeVersion, response.version());
        verify(entities, atLeastOnce()).refresh(v);
        verify(audit).record(eq(actor), eq("LOOKUP_UPDATE"), eq("LOOKUP"), eq(1L),
                argThat(s -> "Java".equals(s.get("name"))),
                argThat(s -> "New Java".equals(s.get("nameEn")) && Integer.valueOf(7).equals(s.get("displayOrder"))));
    }

    @Test void externalIdentityChangeInvalidatesPreviouslyReadToken() {
        LookupValue value = LookupValue.builder().id(1L).type("POST_SKILL").code("ORIGINAL").build();
        long version = AdminLookupVersion.from(value);
        value.setCode("CHANGED");
        when(values.findForUpdate(1L)).thenReturn(Optional.of(value));
        UpdateLookupRequest request = new UpdateLookupRequest(); request.setExpectedVersion(version);
        assertThrows(ConflictException.class, () -> service.update(1L, request));
        verify(values, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test void normalizedNoOpPreservesTokenAndDoesNotWriteOrAudit() {
        LookupValue value = LookupValue.builder().id(1L).type("POST_SKILL").code("JAVA")
                .name("Java").nameEn(null).description("Description").displayOrder(1).build();
        when(values.findForUpdate(1L)).thenReturn(Optional.of(value));
        long version = AdminLookupVersion.from(value);
        UpdateLookupRequest request = new UpdateLookupRequest(); request.setExpectedVersion(version);
        request.setName(" Java "); request.setNameEn(" "); request.setDescription(" Description ");
        request.setDisplayOrder(1);
        assertEquals(version, service.update(1L, request).version());
        verify(values, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test void adminDetailProjectsTokenWithoutChangingTheEntity() {
        LookupValue value = LookupValue.builder().id(1L).type("POST_SKILL").code("JAVA").build();
        when(values.findById(1L)).thenReturn(Optional.of(value));
        assertEquals(AdminLookupVersion.from(value), service.detail(1L).version());
        verify(access).requireAdmin(org.backend.lookup.permissions.LookupPermission.LOOKUP_ADMIN_READ);
        verify(values, never()).saveAndFlush(any());
        verifyNoInteractions(entities, audit);
    }
}
