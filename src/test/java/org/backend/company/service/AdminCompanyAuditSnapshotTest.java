package org.backend.company.service;

import org.backend.company.entity.Company;
import org.backend.address.entity.Address;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class AdminCompanyAuditSnapshotTest {
    @Test
    void auditKeepsOldContactAddressAndImagesWhenManagedEntitiesChange() {
        var address=Address.builder().detailAddress("Old address").latitude(10.0).build();
        var c=Company.builder().phone("Old phone").website("old.example").address(address)
                .imageFileIds(new ArrayList<>(List.of(3L))).build();
        var before=AdminCompanyAuditSnapshot.of(c,1);
        c.setPhone("New phone");c.setWebsite("new.example");address.setDetailAddress("New address");
        c.getImageFileIds().clear();c.getImageFileIds().add(9L);
        var after=AdminCompanyAuditSnapshot.of(c,2);
        assertEquals("Old phone",before.get("phone"));assertEquals("New phone",after.get("phone"));
        assertEquals("old.example",before.get("website"));
        assertEquals("Old address",((Map<?,?>)before.get("address")).get("detailAddress"));
        assertEquals(List.of(3L),before.get("imageFileIds"));assertEquals(List.of(9L),after.get("imageFileIds"));
    }
}
