package org.backend.company.repository;

import org.backend.payment.repository.CompanySubscriptionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Opt-in against an empty, disposable PostgreSQL cluster; never uses application database settings. */
@EnabledIfSystemProperty(named = "company.test.isolated", matches = "true")
class PublicCompanyQueryRepositoryPostgresTest {
    private static final Instant NOW = Instant.parse("2026-11-05T00:00:00Z");

    @Test
    void ranksFeaturedCompaniesAndLoadsCardDataInBatches() throws Exception {
        String url = System.getProperty("company.test.jdbc-url", "");
        assertTrue(url.matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/postgres"));
        Path marker = Path.of(System.getProperty("company.test.cluster-marker", "")).toAbsolutePath().normalize();
        assertEquals(Path.of("target").toAbsolutePath().normalize(), marker.getParent().getParent());
        assertTrue(marker.getParent().getFileName().toString().startsWith("company-query-pg"));
        assertEquals(url, Files.readString(marker).strip());

        var source = new DriverManagerDataSource(url, "company_query_test", "");
        var jdbc = new JdbcTemplate(source);
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema='public'", Integer.class));
        jdbc.execute("""
                CREATE TABLE companies(id bigint PRIMARY KEY, name text, trade_name text, logo_url text,
                    address_id bigint, verification_status text, is_deleted boolean NOT NULL DEFAULT false,
                    created_at timestamptz NOT NULL DEFAULT '2026-11-01');
                CREATE TABLE addresses(id bigint PRIMARY KEY, province_code bigint, is_deleted boolean NOT NULL DEFAULT false);
                CREATE TABLE address_provinces(code bigint PRIMARY KEY, name text);
                CREATE TABLE company_subscriptions(company_id bigint, plan_code text, plan_name text, badge_label text,
                    listing_priority int, starts_at timestamptz, ends_at timestamptz, status text);
                CREATE TABLE subscription_plans(code text, name text, badge_label text, listing_priority int,
                    is_free boolean, is_deleted boolean NOT NULL DEFAULT false);
                CREATE TABLE employer_posts(id bigint PRIMARY KEY, company_id bigint, status text, is_deleted boolean NOT NULL DEFAULT false,
                    active_date timestamptz, expire_date timestamptz);
                CREATE TABLE post_moderation_reviews(id bigint PRIMARY KEY, post_id bigint, new_status text);
                """);
        jdbc.execute("""
                INSERT INTO subscription_plans VALUES ('FREE','Free',NULL,0,true,false);
                INSERT INTO address_provinces VALUES (79,'Ho Chi Minh City');
                INSERT INTO addresses VALUES (1,79,false);
                INSERT INTO companies(id,name,trade_name,logo_url,address_id,verification_status,is_deleted) VALUES
                  (1,'Alpha','100%_IT','/logo/1',1,'VERIFIED',false),
                  (2,'Beta',NULL,NULL,NULL,'VERIFIED',false),
                  (3,'Gamma',NULL,NULL,NULL,'VERIFIED',false),
                  (4,'Delta',NULL,NULL,NULL,'VERIFIED',false),
                  (5,'Private',NULL,NULL,NULL,'PENDING',false),
                  (6,'Hidden',NULL,NULL,NULL,'VERIFIED',false),
                  (7,'Deleted',NULL,NULL,NULL,'VERIFIED',true);
                UPDATE companies SET created_at='2026-11-04' WHERE id=4;
                INSERT INTO company_subscriptions VALUES
                  (1,'VIP','VIP','VIP',1,'2026-11-01','2026-12-01','ACTIVE'),
                  (3,'SUPER_VIP','Super VIP','Super VIP',2,'2026-10-01','2026-11-04','ACTIVE'),
                  (5,'VIP','VIP','VIP',1,'2026-11-01','2026-12-01','ACTIVE');
                INSERT INTO employer_posts(id,company_id,status,active_date,expire_date) VALUES
                  (101,1,'ACTIVE','2026-11-01','2026-12-01'),
                  (102,1,'ACTIVE','2026-11-01','2026-12-01'),
                  (103,1,'ACTIVE','2026-11-06','2026-12-01'),
                  (201,2,'ACTIVE','2026-11-01','2026-12-01'),
                  (202,2,'ACTIVE','2026-11-01','2026-12-01'),
                  (203,2,'ACTIVE','2026-11-01','2026-12-01'),
                  (301,3,'ACTIVE','2026-11-01','2026-12-01'),
                  (302,3,'ACTIVE','2026-11-01','2026-12-01'),
                  (501,5,'ACTIVE','2026-11-01','2026-12-01'),
                  (601,6,'ACTIVE','2026-11-01','2026-12-01'),
                  (701,7,'ACTIVE','2026-11-01','2026-12-01');
                INSERT INTO post_moderation_reviews VALUES
                  (1,101,'HIDDEN'),(2,101,'APPROVED'),(3,102,'REJECTED'),(4,601,'HIDDEN');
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
                var queries = new JpaRepositoryFactory(entityManager).getRepository(PublicCompanyQueryRepository.class);
                var featured = queries.findFeaturedRanks(10, NOW);
                assertEquals(List.of(1L, 2L, 3L), featured.stream()
                        .map(PublicCompanyQueryRepository.FeaturedRank::getCompanyId).toList());
                assertEquals(List.of(1L, 3L, 2L), featured.stream()
                        .map(PublicCompanyQueryRepository.FeaturedRank::getOpenPostCount).toList());
                assertEquals(List.of(1, 0, 0), featured.stream()
                        .map(PublicCompanyQueryRepository.FeaturedRank::getListingPriority).toList());

                var counts = queries.countOpenPosts(List.of(1L, 3L, 6L), NOW).stream()
                        .collect(Collectors.toMap(PublicCompanyQueryRepository.OpenPostCount::getCompanyId,
                                PublicCompanyQueryRepository.OpenPostCount::getOpenPostCount));
                assertEquals(Map.of(1L, 1L, 3L, 2L), counts);

                var companyRepository = new JpaRepositoryFactory(entityManager).getRepository(CompanyRepository.class);
                var profiles = companyRepository.findPublicCardsByIds(List.of(1L, 3L, 6L)).stream()
                        .collect(Collectors.toMap(CompanyRepository.PublicCard::getId, card -> card));
                assertEquals(Set.of(1L, 3L, 6L), profiles.keySet());
                assertEquals(79L, profiles.get(1L).getProvinceCode());
                assertNull(profiles.get(6L).getProvinceCode());

                var subscriptionRepository = new JpaRepositoryFactory(entityManager)
                        .getRepository(CompanySubscriptionRepository.class);
                var currentPlans = subscriptionRepository.findCurrentByCompanyIds(List.of(1L, 3L), NOW);
                assertEquals(List.of(1L), currentPlans.stream()
                        .map(CompanySubscriptionRepository.CurrentPlan::getCompanyId).toList());
                assertEquals("VIP", currentPlans.getFirst().getPlanCode());
            } finally {
                entityManager.close();
            }
        } finally {
            factory.destroy();
        }
    }
}
