package org.backend.post.service;

import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.entity.EmployerPost;
import org.backend.post.enums.PostStatus;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.junit.jupiter.api.Assertions.*;

class PostPublicationPolicyTest {
    private final Instant now = Instant.parse("2026-10-24T00:00:00Z");

    @Test
    void existingActivePostDoesNotNeedFabricatedApproval() {
        assertTrue(existingPost().isOpenForApplications(now));
    }

    @Test
    void draftAndUnverifiedCompanyAreNotPublic() {
        EmployerPost post = existingPost();

        post.setStatus(PostStatus.DRAFT);
        assertFalse(post.isPubliclyVisible(now));

        post.setStatus(PostStatus.ACTIVE);
        post.getCompany().setVerificationStatus(CompanyVerificationStatus.REJECTED);
        assertFalse(post.isPubliclyVisible(now));
    }

    @Test
    void closedAndExpiredRemainReadableWithoutNewApplications() {
        for (PostStatus status : new PostStatus[] {PostStatus.CLOSED, PostStatus.EXPIRED}) {
            EmployerPost post = existingPost();
            post.setStatus(status);

            assertTrue(post.isPubliclyVisible(now));
            assertFalse(post.isOpenForApplications(now));
        }
    }

    @Test
    void publicationAndDeadlineBoundariesRemainUnchanged() {
        EmployerPost post = existingPost();
        post.setActiveDate(now.plusSeconds(1));
        assertFalse(post.isPubliclyVisible(now));

        post.setActiveDate(now);
        post.setExpireDate(now);
        assertTrue(post.isPubliclyVisible(now));
        assertFalse(post.isOpenForApplications(now));
    }

    @Test
    void operationalNotificationFlagIsNotReviewedContent() {
        EmployerPost post = existingPost();
        var before = PostContent.snapshot(post);

        post.setReceiveNotifyNewApplication(true);
        assertEquals(before, PostContent.snapshot(post));

        post.setShowContactInformation(true);
        assertNotEquals(before, PostContent.snapshot(post));
    }

    private EmployerPost existingPost() {
        Company verifiedCompany = Company.builder()
                .verificationStatus(CompanyVerificationStatus.VERIFIED)
                .build();
        return EmployerPost.builder().status(PostStatus.ACTIVE).company(verifiedCompany).build();
    }
}
