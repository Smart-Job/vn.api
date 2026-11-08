package org.backend.post.service;

import lombok.RequiredArgsConstructor;
import org.backend.audit.AdminAuditService;
import org.backend.common.cache.CacheConfig;
import org.backend.common.exception.*;
import org.backend.common.response.PageResponse;
import org.backend.company.enums.CompanyVerificationStatus;
import org.backend.post.dto.request.admin.*;
import org.backend.post.dto.response.PostModerationResponse;
import org.backend.post.entity.*;
import org.backend.post.enums.*;
import org.backend.post.permissions.PostPermission;
import org.backend.post.repository.*;
import org.backend.role.service.AdminAccessPolicy;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.util.StringUtils;
import java.util.*;

@Service @RequiredArgsConstructor
public class AdminPostModerationService {
    private final EmployerPostRepository posts;
    private final PostModerationEventRepository events;
    private final PostPublicationPolicy publication;
    private final PostModerationHistory history;
    private final PostAdditionalContentReader content;
    private final AdminAccessPolicy access;
    private final AdminAuditService audit;

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public PageResponse<PostModerationResponse> queue(PostModerationStatus status,Long companyId,String keyword,
            java.time.Instant createdFrom,java.time.Instant createdTo,Pageable pageable) {
        org.backend.common.dto.BaseFilter.validateRange(createdFrom, createdTo, "createdFrom/createdTo");
        access.requireAdmin(PostPermission.POST_ADMIN_READ);
        Specification<EmployerPost> spec=AdminPostReadService.status(status).and((root,q,cb)->{
            var list=new ArrayList<jakarta.persistence.criteria.Predicate>();
            if(companyId!=null)list.add(cb.equal(root.get("company").get("id"),companyId));
            if(createdFrom!=null)list.add(cb.greaterThanOrEqualTo(root.get("createdAt"),createdFrom));
            if(createdTo!=null)list.add(cb.lessThan(root.get("createdAt"),createdTo));
            if(StringUtils.hasText(keyword))list.add(cb.like(cb.lower(root.get("title")),"%"+keyword.trim().toLowerCase(Locale.ROOT).replace("\\","\\\\").replace("%","\\%").replace("_","\\_")+"%",'\\'));
            return cb.and(list.toArray(jakarta.persistence.criteria.Predicate[]::new));
        });
        var order=PageRequest.of(pageable.getPageNumber(),pageable.getPageSize(),Sort.by("createdAt").ascending().and(Sort.by("id")));
        var page=posts.findAll(spec,order);var states=content.readAll(page.getContent().stream().map(EmployerPost::getId).toList());
        return PageResponse.from(page.map(p->PostModerationResponse.from(p,states.get(p.getId()).state())));
    }
    public PageResponse<PostModerationResponse> queue(PostModerationStatus status,Long companyId,String keyword,Pageable pageable) {
        return queue(status,companyId,keyword,null,null,pageable);
    }
    @Transactional(readOnly=true)
    public PageResponse<PostModerationEvent> histories(Long id,java.time.Instant occurredFrom,java.time.Instant occurredTo,Pageable pageable) {
        org.backend.common.dto.BaseFilter.validateRange(occurredFrom, occurredTo, "occurredFrom/occurredTo");
        access.requireAdmin(PostPermission.POST_ADMIN_READ);
        if(!posts.existsById(id))throw new ResourceNotFoundException(ErrorMessage.EMPLOYER_POST_NOT_FOUND);
        if(occurredFrom==null&&occurredTo==null)
            return PageResponse.from(events.findByPostIdOrderByOccurredAtDescIdDesc(id,pageable));
        return PageResponse.from(events.findAll((root,query,cb)->{
            var predicates=new ArrayList<jakarta.persistence.criteria.Predicate>();
            predicates.add(cb.equal(root.get("postId"),id));
            if(occurredFrom!=null)predicates.add(cb.greaterThanOrEqualTo(root.get("occurredAt"),occurredFrom));
            if(occurredTo!=null)predicates.add(cb.lessThan(root.get("occurredAt"),occurredTo));
            return cb.and(predicates.toArray(jakarta.persistence.criteria.Predicate[]::new));
        },PageRequest.of(pageable.getPageNumber(),pageable.getPageSize(),Sort.by(Sort.Direction.DESC,"occurredAt","id"))));
    }
    public PageResponse<PostModerationEvent> histories(Long id,Pageable pageable) {
        return histories(id,null,null,pageable);
    }
    @Transactional @CacheEvict(cacheNames={CacheConfig.PUBLIC_POST_SEARCH,CacheConfig.PUBLIC_POST_DETAIL},allEntries=true)
    public PostModerationResponse approve(Long id,PostReviewRequest r){return decide(id,r,null,PostModerationStatus.APPROVED);}
    @Transactional @CacheEvict(cacheNames={CacheConfig.PUBLIC_POST_SEARCH,CacheConfig.PUBLIC_POST_DETAIL},allEntries=true)
    public PostModerationResponse reject(Long id,PostRejectRequest r){return decide(id,r,reason(r.getReason()),PostModerationStatus.REJECTED);}
    private PostModerationResponse decide(Long id,PostReviewRequest request,String reason,PostModerationStatus target) {
        var actor=access.beginMutation(PostPermission.POST_ADMIN_REVIEW);var post=publication.lockPost(id);var current=content.read(id);
        PostPublicationPolicy.requireVersion(current.state(),request.getExpectedVersion());
        var previous=current.state().moderationStatus();
        boolean reconsider=previous==PostModerationStatus.REJECTED&&target==PostModerationStatus.APPROVED;
        if((previous!=PostModerationStatus.PENDING&&!reconsider)||!Objects.equals(request.getExpectedContentRevision(),current.state().contentRevision()))
            throw new ConflictException(ErrorMessage.POST_MODIFIED);
        if(reconsider&&!StringUtils.hasText(request.getNote()))throw new BadRequestException("A note is required to reconsider a rejection");
        if(!post.isOpenForApplications(java.time.Instant.now()))throw new ConflictException(ErrorMessage.POST_MODIFIED);
        if(target==PostModerationStatus.APPROVED){
            if(post.getCompany().getVerificationStatus()!=CompanyVerificationStatus.VERIFIED)throw new ConflictException(ErrorMessage.EMPLOYER_POST_COMPANY_NOT_VERIFIED);
            PostPublicationPolicy.requireReviewable(post);
        }
        if(request.getNote()!=null&&request.getNote().length()>500)throw new BadRequestException("Note exceeds 500 characters");
        history.record(post,actor,target.name(),target,current,reason==null?request.getNote():reason,request.getNote());
        var after=content.read(id);
        var afterState=state(after);
        if(request.getNote()!=null)afterState.put("note",request.getNote());
        audit.record(actor,"POST_"+target.name(),"POST",id,state(current),afterState);
        return PostModerationResponse.from(post,after.state());
    }
    @Transactional @CacheEvict(cacheNames={CacheConfig.PUBLIC_POST_SEARCH,CacheConfig.PUBLIC_POST_DETAIL},allEntries=true)
    public PostModerationResponse hide(Long id,PostModerateRequest r){return moderate(id,r,false);}
    @Transactional @CacheEvict(cacheNames={CacheConfig.PUBLIC_POST_SEARCH,CacheConfig.PUBLIC_POST_DETAIL},allEntries=true)
    public PostModerationResponse restore(Long id,PostModerateRequest r){return moderate(id,r,true);}
    private PostModerationResponse moderate(Long id,PostModerateRequest request,boolean restore) {
        var actor=access.beginMutation(PostPermission.POST_ADMIN_MODERATE);var post=publication.lockPost(id);var current=content.read(id);
        PostPublicationPolicy.requireVersion(current.state(),request.getExpectedVersion());
        if(restore?!current.state().publicationHeld():
                current.state().publicationHeld())
            throw new ConflictException(ErrorMessage.POST_MODIFIED);
        if(restore && current.state().moderationStatus()!=PostModerationStatus.HIDDEN)
            access.requireAdmin(PostPermission.POST_ADMIN_REVIEW);
        var target=restore?PostModerationStatus.NOT_SUBMITTED:PostModerationStatus.HIDDEN;
        history.record(post,actor,restore?"RESTORE":"HIDE",target,current,reason(request.getReason()));
        var after=content.read(id);audit.record(actor,restore?"POST_RESTORE":"POST_HIDE","POST",id,state(current),state(after));
        return PostModerationResponse.from(post,after.state());
    }
    private String reason(String s){if(!StringUtils.hasText(s)||s.length()>500)throw new BadRequestException("A reason of 1 to 500 characters is required");return s.trim();}
    private Map<String,Object> state(PostAdditionalContentReader.Content c){
        Map<String,Object> m=new LinkedHashMap<>();m.put("version",c.state().version());m.put("contentRevision",c.state().contentRevision());
        m.put("moderationStatus",c.state().moderationStatus());m.put("reason",c.state().moderationReason());m.put("publicationHeld",c.state().publicationHeld());return m;
    }
}
