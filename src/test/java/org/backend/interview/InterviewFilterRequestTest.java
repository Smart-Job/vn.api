package org.backend.interview;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;
import org.backend.interview.dto.request.InterviewFilterRequest;
import org.backend.interview.entity.Interview;
import org.junit.jupiter.api.Test;

import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class InterviewFilterRequestTest {

    @Test
    void recruitmentRoundFiltersThroughApplication() {
        InterviewFilterRequest filter = new InterviewFilterRequest();
        filter.setRecruitmentRound(2);

        @SuppressWarnings("unchecked")
        Root<Interview> root = mock(Root.class);
        Path<?> application = mock(Path.class);
        Path<?> recruitmentRound = mock(Path.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        @SuppressWarnings("unchecked")
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        doReturn(application).when(root).get("application");
        doReturn(recruitmentRound).when(application).get("recruitmentRound");

        filter.toSpecification().toPredicate(root, query, cb);

        verify(cb).equal(recruitmentRound, 2);
    }
}
