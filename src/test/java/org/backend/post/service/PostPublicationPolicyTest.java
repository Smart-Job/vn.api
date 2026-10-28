package org.backend.post.service;

import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class PostPublicationPolicyTest {
    private final Instant now=Instant.parse("2026-10-24T00:00:00Z");
    private EmployerPost existing(){return EmployerPost.builder().status(PostStatus.ACTIVE).company(Company.builder().verificationStatus(CompanyVerificationStatus.VERIFIED).build()).build();}
    @Test void existingActivePostDoesNotNeedFabricatedApproval(){assertTrue(existing().isOpenForApplications(now));}
    @Test void draftAndUnverifiedCompanyAreNotPublic(){var p=existing();p.setStatus(PostStatus.DRAFT);assertFalse(p.isPubliclyVisible(now));p.setStatus(PostStatus.ACTIVE);p.getCompany().setVerificationStatus(CompanyVerificationStatus.REJECTED);assertFalse(p.isPubliclyVisible(now));}
    @Test void closedAndExpiredRemainReadableWithoutNewApplications(){for(var s:new PostStatus[]{PostStatus.CLOSED,PostStatus.EXPIRED}){var p=existing();p.setStatus(s);assertTrue(p.isPubliclyVisible(now));assertFalse(p.isOpenForApplications(now));}}
    @Test void publicationAndDeadlineBoundariesRemainUnchanged(){var p=existing();p.setActiveDate(now.plusSeconds(1));assertFalse(p.isPubliclyVisible(now));p.setActiveDate(now);p.setExpireDate(now);assertTrue(p.isPubliclyVisible(now));assertFalse(p.isOpenForApplications(now));}
    @Test void operationalNotificationFlagIsNotReviewedContent(){var p=existing();var before=PostContent.snapshot(p);p.setReceiveNotifyNewApplication(true);assertEquals(before,PostContent.snapshot(p));p.setShowContactInformation(true);assertNotEquals(before,PostContent.snapshot(p));}
}
