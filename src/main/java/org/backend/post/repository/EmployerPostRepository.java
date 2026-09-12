package org.backend.post.repository;

import org.backend.post.entity.EmployerPost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface EmployerPostRepository extends JpaRepository<EmployerPost, Long>, JpaSpecificationExecutor<EmployerPost> {
}
