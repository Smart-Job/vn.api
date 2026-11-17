package org.backend.post.service;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.backend.company.entity.Company;
import org.backend.company.repository.CompanyRepository;
import org.backend.post.entity.EmployerPost;
import org.backend.post.entity.EmployerPostSalary;
import org.backend.post.repository.EmployerPostRepository;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PostPublicationPolicyLockTest {

    @Test
    void lockingPostRefreshesEntityButNotEmbeddedSalary() {
        EmployerPostRepository posts = mock(EmployerPostRepository.class);
        CompanyRepository companies = mock(CompanyRepository.class);
        EntityManager entities = mock(EntityManager.class);
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        PostPublicationPolicy policy = new PostPublicationPolicy(posts, companies, entities, jdbc);

        Company company = Company.builder().id(3L).build();
        EmployerPostSalary salary = new EmployerPostSalary();
        EmployerPost post = EmployerPost.builder().id(7L).company(company).salary(salary).build();
        when(posts.findCompanyId(7L)).thenReturn(Optional.of(3L));
        when(companies.findForUpdate(3L)).thenReturn(Optional.of(company));
        when(posts.findForUpdate(7L)).thenReturn(Optional.of(post));

        assertSame(post, policy.lockPost(7L));

        verify(entities).refresh(company);
        verify(entities, org.mockito.Mockito.times(2)).refresh(post);
        verify(entities, never()).refresh(same(salary), any(LockModeType.class));
    }
}
