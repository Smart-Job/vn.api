package org.backend.post.service;

import org.backend.post.entity.*;
import org.backend.post.enums.PostModerationStatus;
import org.backend.post.repository.PostModerationEventRepository;
import org.backend.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.*;

@Service
public class PostModerationHistory {
    private final PostModerationEventRepository events;

    public PostModerationHistory(PostModerationEventRepository events) {
        this.events = events;
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void record(EmployerPost post,User actor,String action,PostModerationStatus target,
                       PostAdditionalContentReader.Content current,String reason) {
        record(post,actor,action,target,current,reason,null);
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void record(EmployerPost post,User actor,String action,PostModerationStatus target,
                       PostAdditionalContentReader.Content current,String reason,String note) {
        var snapshot=PostContent.snapshot(post);
        snapshot.put("additionalContent",current.reviewed());snapshot.put("reviewContent",current.reviewContent());
        snapshot.put("operationalSettings",current.fields());
        if(note!=null)snapshot.put("note",note);
        events.saveAndFlush(new PostModerationEvent(post,actor,action,"ADMIN",current.state().moderationStatus(),target,
                current.state().contentRevision(),current.state().version(),reason,snapshot));
    }
}
