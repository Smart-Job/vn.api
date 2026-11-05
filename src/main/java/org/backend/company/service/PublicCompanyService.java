package org.backend.company.service;

import org.backend.company.dto.response.PublicCompanyResponse;
import org.backend.company.dto.response.PublicCompanyCardResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.springframework.data.domain.Page;

import java.util.List;

public interface PublicCompanyService {
    List<PublicCompanyCardResponse> featured(Integer limit);

    Page<PublicCompanyCardResponse> search(String keyword, Integer page, Integer size);

    PublicCompanyResponse getCompany(Long id);

    Page<EmployerPostResponse> getOpenPosts(Long id, Integer page, Integer size);
}
