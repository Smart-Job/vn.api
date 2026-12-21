package org.backend.post.service;

import org.backend.post.dto.request.PublicPostFilterRequest;
import org.backend.post.dto.request.PublicPostFilterRequest.PublicPostSort;
import org.backend.post.repository.EmployerPostRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Opt-in against an empty, disposable PostgreSQL cluster; never uses application database settings. */
@EnabledIfSystemProperty(named = "post.test.isolated", matches = "true")
class PublicPostSearchPostgresTest {
    public interface PostId {
        Long getId();
    }

    @Test
    void prioritizesActiveFeaturedPostsBeforePaginationAndPreservesExplicitSorts() throws Exception {
        String url = System.getProperty("post.test.jdbc-url", "");
        assertTrue(url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/postgres"));
        Path marker = Path.of(System.getProperty("post.test.cluster-marker", "")).toAbsolutePath().normalize();
        assertEquals(Path.of("target").toAbsolutePath().normalize(), marker.getParent().getParent());
        assertTrue(marker.getParent().getFileName().toString().startsWith("post-search-pg"));
        assertEquals(url, Files.readString(marker).strip());

        var source = new DriverManagerDataSource(url, "post_search_test", "");
        var jdbc = new JdbcTemplate(source);
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema='public'", Integer.class));
        jdbc.execute("""
                CREATE TABLE companies(id bigint PRIMARY KEY, verification_status text, is_deleted boolean NOT NULL DEFAULT false);
                CREATE TABLE employer_posts(id bigint PRIMARY KEY, company_id bigint, status text,
                    is_deleted boolean NOT NULL DEFAULT false, active_date timestamptz, expire_date timestamptz,
                    featured_until timestamptz, listing_priority int);
                CREATE TABLE post_moderation_reviews(id bigint PRIMARY KEY, post_id bigint, new_status text);
                INSERT INTO companies VALUES (1,'VERIFIED',false);
                INSERT INTO employer_posts(id,company_id,status,active_date,expire_date,featured_until,listing_priority) VALUES
                  (1,1,'ACTIVE',now()-interval '6 days',now()+interval '1 day',now()+interval '1 day',0),
                  (2,1,'ACTIVE',now()-interval '5 days',now()+interval '2 days',now()+interval '2 days',1),
                  (3,1,'ACTIVE',now()-interval '4 days',now()+interval '3 days',now()+interval '1 day',1),
                  (4,1,'ACTIVE',now()-interval '1 day',now()+interval '4 days',NULL,2),
                  (5,1,'ACTIVE',now()-interval '2 days',now()+interval '5 days',now()-interval '1 day',2),
                  (6,1,'ACTIVE',now()-interval '2 days',now()+interval '6 days',NULL,2);
                """);

        var factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(source);
        factory.setPackagesToScan("org.backend");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "none",
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy"));
        factory.afterPropertiesSet();
        try {
            var entityManager = factory.getObject().createEntityManager();
            try {
                var repository = new JpaRepositoryFactory(entityManager).getRepository(EmployerPostRepository.class);
                var filter = new PublicPostFilterRequest();
                assertEquals(List.of(3L, 2L, 1L, 4L, 6L, 5L), ids(repository, filter));

                filter.setSort(PublicPostSort.DEFAULT);
                filter.setSize(2);
                var firstPage = repository.findBy(filter.toSpecification(), query ->
                        query.as(PostId.class).page(filter.toPageable()));
                assertEquals(List.of(3L, 2L), firstPage.map(PostId::getId).getContent());
                assertEquals(6, firstPage.getTotalElements());
                filter.setPage(1);
                assertEquals(List.of(1L, 4L), ids(repository, filter));
                filter.setPage(2);
                assertEquals(List.of(6L, 5L), ids(repository, filter));

                filter.setPage(0);
                filter.setSize(20);
                filter.setSort(PublicPostSort.NEWEST);
                assertEquals(List.of(4L, 6L, 5L, 3L, 2L, 1L), ids(repository, filter));
                filter.setSort(PublicPostSort.EXPIRING_SOON);
                assertEquals(List.of(1L, 2L, 3L, 4L, 5L, 6L), ids(repository, filter));

                filter.setSort(PublicPostSort.DEFAULT);
                filter.setFeaturedOnly(true);
                assertEquals(List.of(3L, 2L, 1L), ids(repository, filter));
                jdbc.update("UPDATE employer_posts SET featured_until=now()-interval '1 day' WHERE id=3");
                assertEquals(List.of(2L, 1L), ids(repository, filter));
                filter.setFeaturedOnly(false);
                assertEquals(List.of(2L, 1L, 4L, 6L, 5L, 3L), ids(repository, filter));
            } finally {
                entityManager.close();
            }
        } finally {
            factory.destroy();
        }
    }

    private List<Long> ids(EmployerPostRepository repository, PublicPostFilterRequest filter) {
        return repository.findBy(filter.toSpecification(), query ->
                query.as(PostId.class).page(filter.toPageable())).map(PostId::getId).getContent();
    }
}
