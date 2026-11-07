package org.backend.post.service;

import org.backend.post.dto.request.CreateEmployerPostRequest;
import org.backend.post.dto.request.EmployerPostFilterRequest;
import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.post.dto.request.UpdateEmployerPostRequest;
import org.backend.post.dto.request.UpdateEmployerPostStatusRequest;
import org.backend.post.dto.response.CreateEmployerPostResponse;
import org.backend.post.dto.response.EmployerPostResponse;
import org.backend.post.dto.response.RecruitmentRoundResponse;
import org.backend.post.entity.EmployerPost;
import org.springframework.data.domain.Page;

import java.util.List;

public interface EmployerPostService {

    Page<EmployerPostResponse> searchCurrentEmployerPosts(EmployerPostFilterRequest request);

    CreateEmployerPostResponse createEmployerPost(CreateEmployerPostRequest request);

    EmployerPostResponse updateEmployerPost(Long id, UpdateEmployerPostRequest request);

    EmployerPostResponse getEmployerPost(Long id);

    List<RecruitmentRoundResponse> recruitmentRounds(Long id);

    EmployerPostResponse updateEmployerPostStatus(Long id, UpdateEmployerPostStatusRequest request);

    void deleteEmployerPost(Long id);

    Page<EmployerPostResponse> searchPublicPosts(PublicPostFilterRequest request);

    /** Khối "Việc làm nổi bật": tin đang nổi bật khớp bộ lọc, xoay vòng theo giờ, tối đa {@code limit} tin. */
    java.util.List<EmployerPostResponse> searchFeaturedPosts(PublicPostFilterRequest request, int limit);

    EmployerPostResponse getPublicPost(Long id);

    /** Open jobs ranked by their similarity to a public post. */
    List<EmployerPostResponse> findSimilarPublicPosts(Long id, int limit);

    /** Maps posts the caller already checked as public, e.g. home-screen rankings. */
    List<EmployerPostResponse> toPublicResponses(List<EmployerPost> posts);

    Page<EmployerPostResponse> searchAdminPosts(EmployerPostFilterRequest request);

    EmployerPostResponse getAdminPost(Long id);
}
