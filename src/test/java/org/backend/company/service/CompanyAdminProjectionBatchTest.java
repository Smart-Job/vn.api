package org.backend.company.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.sql.ResultSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CompanyAdminProjectionBatchTest {
    @Test void pageMetadataUsesOneQueryAndMapsByRequestIdRatherThanResultOrder() throws Exception {
        var jdbc = mock(NamedParameterJdbcTemplate.class);
        var projection = new CompanyAdminProjection(jdbc, mock(EntityManager.class));
        var first = mock(ResultSet.class);
        when(first.getLong("request_id")).thenReturn(18L);
        when(first.getLong("version")).thenReturn(901L);
        when(first.getObject("reviewer_user_id", Long.class)).thenReturn(4L);
        when(first.getString("reviewer_name")).thenReturn("Reviewer");
        when(first.getString("note")).thenReturn("Checked");
        var second = mock(ResultSet.class);
        when(second.getLong("request_id")).thenReturn(7L);
        when(second.getLong("version")).thenReturn(902L);
        doAnswer(invocation -> {
            RowMapper<Map.Entry<Long, CompanyAdminProjection.RequestMetadata>> mapper = invocation.getArgument(2);
            return List.of(mapper.mapRow(first, 0), mapper.mapRow(second, 1));
        }).when(jdbc).query(eq(CompanyAdminProjection.REQUESTS_SQL), eq(Map.of("ids", List.of(7L, 18L))),
                org.mockito.ArgumentMatchers.<RowMapper<Map.Entry<Long, CompanyAdminProjection.RequestMetadata>>>any());

        var result = projection.requests(List.of(7L, 18L));

        assertEquals(2, result.size());
        assertEquals(new CompanyAdminProjection.RequestMetadata(901L, 4L, "Reviewer", "Checked"), result.get(18L));
        assertEquals(new CompanyAdminProjection.RequestMetadata(902L, null, null, null), result.get(7L));
        verify(jdbc, times(1)).query(eq(CompanyAdminProjection.REQUESTS_SQL), anyMap(),
                org.mockito.ArgumentMatchers.<RowMapper<Map.Entry<Long, CompanyAdminProjection.RequestMetadata>>>any());
        verifyNoMoreInteractions(jdbc);
    }

    @Test void emptyPageDoesNotQueryTheDatabase() {
        var jdbc = mock(NamedParameterJdbcTemplate.class);
        var projection = new CompanyAdminProjection(jdbc, mock(EntityManager.class));
        assertTrue(projection.requests(List.of()).isEmpty());
        verifyNoInteractions(jdbc);
    }
}
