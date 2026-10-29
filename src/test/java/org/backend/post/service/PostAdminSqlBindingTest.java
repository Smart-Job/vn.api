package org.backend.post.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.*;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class PostAdminSqlBindingTest {
    @Test void bitwiseVersionMaskIsNotMistakenForANamedParameter() {
        var sql="SELECT r.* FROM ("+PostAdditionalSql.PROJECTION+")r WHERE r.id IN (:ids)";
        var parameters=new MapSqlParameterSource("ids",List.of(1L));
        var parsed=NamedParameterUtils.parseSqlStatement(sql);
        assertDoesNotThrow(()->NamedParameterUtils.buildValueArray(parsed,parameters,null));
        assertEquals(1,NamedParameterUtils.buildValueArray(parsed,parameters,null).length);
    }
}
