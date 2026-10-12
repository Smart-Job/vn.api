package org.backend.application.service;

import org.backend.application.dto.request.ApplicationFilterRequest;
import org.backend.application.dto.request.ChangeApplicationResumeRequest;
import org.backend.application.dto.request.SubmitApplicationRequest;
import org.backend.application.dto.request.WithdrawApplicationRequest;
import org.backend.application.dto.response.ApplicationResponse;
import org.backend.application.dto.response.ApplyEligibilityResponse;
import org.backend.common.response.PageResponse;
import org.backend.resume.dto.response.ResumeContentResponse;

public interface ApplicationService {
    ApplyEligibilityResponse checkEligibility(Long postId);
    ApplicationResponse submit(Long postId, SubmitApplicationRequest request);
    PageResponse<ApplicationResponse> search(ApplicationFilterRequest request);
    ApplicationResponse get(Long id);
    ResumeContentResponse resume(Long id);
    ApplicationResponse changeResume(Long id, ChangeApplicationResumeRequest request);
    ApplicationResponse withdraw(Long id, WithdrawApplicationRequest request);
}
