package org.backend.company.service;

import org.backend.company.dto.response.PublicCompanyResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.springframework.data.domain.Page;

public interface PublicCompanyService {
    PublicCompanyResponse getCompany(Long id);

    Page<EmployerPostResponse> getOpenPosts(Long id, Integer page, Integer size);
}
