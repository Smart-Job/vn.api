package org.backend.company.service;

import org.backend.company.dto.response.PublicCompanyResponse;
import org.backend.company.dto.response.PublicCompanyCardResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.springframework.data.domain.Page;

import java.util.List;
import java.time.Instant;

public interface PublicCompanyService {
    List<PublicCompanyCardResponse> featured(Integer limit);

    Page<PublicCompanyCardResponse> search(String keyword, Instant createdFrom, Instant createdTo, Integer page, Integer size);

    default Page<PublicCompanyCardResponse> search(String keyword, Integer page, Integer size) {
        return search(keyword, null, null, page, size);
    }

    PublicCompanyResponse getCompany(Long id);

    Page<EmployerPostResponse> getOpenPosts(Long id, Instant createdFrom, Instant createdTo,
            Instant postedFrom, Instant postedTo, Integer page, Integer size);

    default Page<EmployerPostResponse> getOpenPosts(Long id, Integer page, Integer size) {
        return getOpenPosts(id, null, null, null, null, page, size);
    }
}
