package org.backend.company.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.backend.company.dto.response.CompanyVerificationRequestResponse;
import org.backend.company.dto.response.admin.AdminCompanyVerificationRequestResponse;
import org.backend.company.entity.Company;
import org.backend.company.entity.CompanyVerificationRequest;
import org.hibernate.annotations.Formula;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class CompanyAdminMappingTest {
    @Test void ordinaryEntityReadsDoNotSelectAnyAdminTablesOrMetadata() {
        for (var entity : new Class<?>[]{Company.class, CompanyVerificationRequest.class}) {
            assertTrue(Arrays.stream(entity.getDeclaredFields()).noneMatch(field -> field.isAnnotationPresent(Formula.class)));
            for (String field : new String[]{"version", "verificationNote", "reviewerUserId", "reviewerName", "note"}) {
                assertThrows(NoSuchFieldException.class, () -> entity.getDeclaredField(field));
            }
        }
    }

    @Test void adminProjectionIncludesExistingReviewerAndVersionWithoutExpandingEmployerResponse() {
        var request = CompanyVerificationRequest.builder().id(4L).company(Company.builder().id(9L).build()).build();
        var metadata = new CompanyAdminProjection.RequestMetadata(123L, 11L, "Reviewer", "Evidence checked");
        var admin = AdminCompanyVerificationRequestResponse.from(request, metadata);
        assertEquals(123L, admin.getVersion());
        assertEquals(11L, admin.getReviewerUserId());
        assertEquals("Reviewer", admin.getReviewerName());
        assertEquals("Evidence checked", admin.getNote());
        var employerJson = new ObjectMapper().findAndRegisterModules().valueToTree(CompanyVerificationRequestResponse.from(request));
        assertFalse(employerJson.has("version"));
        assertFalse(employerJson.has("companyName"));
        assertFalse(employerJson.has("taxCode"));
    }

}
