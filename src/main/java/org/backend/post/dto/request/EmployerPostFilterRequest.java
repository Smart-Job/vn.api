package org.backend.post.dto.request;

import lombok.Getter;
import lombok.Setter;
import org.backend.post.enums.PostStatus;

@Getter
@Setter
public class EmployerPostFilterRequest {

    private String keyword;
    private PostStatus status;
    private Integer page = 0;
    private Integer size = 20;
}
