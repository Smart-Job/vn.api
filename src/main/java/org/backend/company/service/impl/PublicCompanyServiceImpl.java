package org.backend.company.service.impl;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.ErrorMessage;
import org.backend.common.exception.ResourceNotFoundException;
import org.backend.company.dto.response.PublicCompanyResponse;
import org.backend.company.entity.Company;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.company.repository.CompanyRepository;
import org.backend.company.service.PublicCompanyService;
import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.entity.EmployerPost;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.service.EmployerPostService;
import org.backend.post.service.PostPublicationPolicy;
import org.springframework.data.domain.Page;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class PublicCompanyServiceImpl implements PublicCompanyService {
    private final CompanyRepository companies;
    private final EmployerPostRepository posts;
    private final EmployerPostService postService;

    @Override
    @Transactional(readOnly = true)
    public PublicCompanyResponse getCompany(Long id) {
        Company company = requirePublicCompany(id);
        Specification<EmployerPost> sameCompany = (root, query, cb) -> cb.equal(root.get("company").get("id"), id);
        long openPostCount = posts.count(PostPublicationPolicy.openSpecification(Instant.now()).and(sameCompany));
        return PublicCompanyResponse.from(company, openPostCount);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<EmployerPostResponse> getOpenPosts(Long id, Integer page, Integer size) {
        requirePublicCompany(id);
        PublicPostFilterRequest filter = new PublicPostFilterRequest();
        filter.setCompanyId(id);
        filter.setPage(page);
        filter.setSize(size);
        filter.setSort(PublicPostFilterRequest.PublicPostSort.NEWEST);
        return postService.searchPublicPosts(filter);
    }

    private Company requirePublicCompany(Long id) {
        return companies.findById(id)
                .filter(company -> company.getVerificationStatus() == CompanyVerificationStatus.VERIFIED)
                .orElseThrow(() -> new ResourceNotFoundException(ErrorMessage.PUBLIC_COMPANY_NOT_FOUND));
    }
}
