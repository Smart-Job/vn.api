package org.backend.post.service;

import lombok.RequiredArgsConstructor;
import org.backend.common.exception.*;
import org.backend.lookup.constant.LookupTypes;
import org.backend.lookup.dto.response.LookupValueResponse;
import org.backend.lookup.service.LookupService;
import org.backend.post.dto.request.admin.AdminPostFilterRequest;
import org.backend.post.dto.response.*;
import org.backend.post.entity.*;
import org.backend.post.enums.PostModerationStatus;
import org.backend.post.permissions.PostPermission;
import org.backend.post.repository.EmployerPostRepository;
import org.backend.post.repository.AdminPostRiskAssessmentRepository;
import org.backend.role.service.AdminAccessPolicy;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;

@Service @RequiredArgsConstructor
public class AdminPostReadService {
    private final EmployerPostRepository posts;
    private final LookupService lookups;
    private final PostAdditionalContentReader content;
    private final AdminAccessPolicy access;
    private final AdminPostRiskAssessmentRepository riskAssessments;
    private final ObjectMapper mapper;

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Page<AdminPostResponse> searchAdminPosts(AdminPostFilterRequest request) {
        access.requireAdmin(PostPermission.POST_ADMIN_READ);
        var filter=request==null?new AdminPostFilterRequest():request;
        var spec=filter.toSpecification().and(status(filter.getModerationStatus())).and(held(filter.getPublicationHeld()));
        if (Boolean.TRUE.equals(filter.getVisibleHighRiskOnly())) {
            spec = spec.and(AdminPostRiskSpecification.visibleHighRisk(java.time.Instant.now()));
        }
        var page=posts.findAll(spec,filter.toPageable());
        var details=content.readAll(page.getContent().stream().map(EmployerPost::getId).toList());
        var risk=risks(page.getContent().stream().map(EmployerPost::getId).toList());
        return page.map(p->response(p,details.get(p.getId()),risk.get(p.getId())));
    }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public AdminPostResponse getAdminPost(Long id) {
        access.requireAdmin(PostPermission.POST_ADMIN_READ);
        EmployerPost post=posts.findById(id).orElseThrow(()->new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND));
        return response(post,content.read(id),risks(List.of(id)).get(id));
    }

    public static Specification<EmployerPost> status(PostModerationStatus selected) {
        return (root,query,cb)->{
            if(selected==null)return cb.conjunction();
            var q=query.subquery(Long.class);var state=q.from(AdminPostReviewProjection.class);
            q.select(state.get("id")).where(cb.equal(state.get("id"),root.get("id")),cb.equal(state.get("moderationStatus"),selected));
            return cb.exists(q);
        };
    }

    public static Specification<EmployerPost> held(Boolean selected) {
        return (root,query,cb)->{
            if(selected==null)return cb.conjunction();
            var q=query.subquery(Long.class);var state=q.from(AdminPostHoldProjection.class);
            q.select(state.get("id")).where(cb.equal(state.get("id"),root.get("id")),cb.equal(state.get("publicationHeld"),selected));
            return cb.exists(q);
        };
    }

    private AdminPostResponse response(EmployerPost p,PostAdditionalContentReader.Content c,
                                       AdminPostRiskAssessmentResponse riskAssessment) {
        if(c==null)throw new ConflictException(ErrorMessage.POST_MODIFIED);
        var base=EmployerPostResponse.from(p,one(LookupTypes.POST_EXPERIENCE_LEVEL,p.getExperienceLevelCode()),
                many(LookupTypes.POST_SKILL,p.getSkillCodes()),many(LookupTypes.POST_BENEFIT,p.getBenefitCodes()),
                one(LookupTypes.POST_JOB_POSITION,p.getJobPositionCode()));
        Boolean current=c.state().lastReviewedAt()==null?null:c.contentCurrent();
        return new AdminPostResponse(base,c.fields(),c.state(),current,riskAssessment);
    }
    private Map<Long,AdminPostRiskAssessmentResponse> risks(List<Long> ids) {
        if(ids.isEmpty())return Map.of();
        Map<Long,AdminPostRiskAssessmentResponse> result=new HashMap<>();
        for(var assessment:riskAssessments.findByPostIdIn(ids)){
            AdminPostRiskReviewResponse data=null;
            if(assessment.getResultJson()!=null){
                try{data=mapper.readValue(assessment.getResultJson(),AdminPostRiskReviewResponse.class);}
                catch(Exception ignored){/* A corrupt AI payload is omitted; the post itself remains readable. */}
            }
            result.put(assessment.getPostId(),new AdminPostRiskAssessmentResponse(assessment.getStatus(),data));
        }
        return result;
    }
    private LookupValueResponse one(String type,String code){return code==null?null:many(type,List.of(code)).stream().findFirst().orElse(null);}
    private List<LookupValueResponse> many(String type,List<String> codes){return codes==null||codes.isEmpty()?List.of():lookups.resolveReferences(type,codes);}
}
