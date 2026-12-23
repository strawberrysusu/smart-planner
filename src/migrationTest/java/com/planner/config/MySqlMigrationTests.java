package com.planner.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.mysql.MySQLContainer;

import com.planner.SmartPlannerApplication;

class MySqlMigrationTests {

    // deploy/create-db.sh와 동일하게 앱 계정에 DROP 등 관리자 권한을 주지 않는다.
    private static final String GRANTS = """
            REVOKE ALL PRIVILEGES, GRANT OPTION FROM 'planner'@'%';
            GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
                ON planner_migration_test.* TO 'planner'@'%';
            """;

    @ParameterizedTest(name = "운영 마이그레이션과 엔티티 검증 (기존 V1 스키마 = {0})")
    @ValueSource(booleans = { false, true })
    void migrateAndValidate(boolean existingSchema) throws SQLException {
        try (var mysql = new MySQLContainer("mysql:8.0.46")
                .withDatabaseName("planner_migration_test")
                .withUsername("planner")
                .withCopyToContainer(Transferable.of(GRANTS), "/docker-entrypoint-initdb.d/app-grants.sql")
                .withPassword(UUID.randomUUID().toString())) {
            mysql.start();
            var database = new DriverManagerDataSource(mysql.getJdbcUrl(), mysql.getUsername(), mysql.getPassword());
            if (existingSchema) {
                // Flyway 도입 전부터 쓰던 DB에는 표만 있고 마이그레이션 이력은 없다.
                new ResourceDatabasePopulator(new ClassPathResource("db/migration/V1__planner_schema.sql"))
                        .execute(database);
            }

            var app = new SpringApplication(SmartPlannerApplication.class);
            app.setWebApplicationType(WebApplicationType.NONE);
            app.setAdditionalProfiles("prod");
            app.addInitializers(context -> TestPropertyValues.of(
                    "spring.datasource.url=" + mysql.getJdbcUrl(),
                    "spring.datasource.username=" + mysql.getUsername(),
                    "spring.datasource.password=" + mysql.getPassword(),
                    "spring.flyway.url=" + mysql.getJdbcUrl(),
                    "spring.flyway.user=" + mysql.getUsername(),
                    "spring.flyway.password=" + mysql.getPassword(),
                    "spring.flyway.validate-migration-naming=true",
                    "planner.reminders.enabled=false",
                    "planner.geo.enabled=false"
            ).applyTo(context));
            try (var context = app.run()) {
                var env = context.getEnvironment();
                assertThat(env.getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
                assertThat(env.getProperty("spring.sql.init.mode")).isEqualTo("never");
                var flyway = context.getBean(Flyway.class);
                flyway.validate();
                assertThat(flyway.info().pending()).isEmpty();
                var history = new JdbcTemplate(database).queryForList(
                        "select concat(version, ':', type) from flyway_schema_history where success and version is not null order by installed_rank",
                        String.class);
                assertThat(history).startsWith(existingSchema ? "1:BASELINE" : "1:SQL", "2:SQL", "3:SQL", "4:SQL");
                assertThat(context.getBean(SchemaCheck.class).findMissing(context.getBean(DataSource.class))).isEmpty();
                // 이끼풀 경제의 업적·출석 기록(금액 0)도 저장할 수 있어야 일정 추가가 실패하지 않는다.
                new JdbcTemplate(database).update("insert into spoon_entries (user_id, kind, amount, requested_amount, source_key, month_key, week_start, created_at) values (1, ?, 0, 0, ?, ?, ?, now())",
                        "EVENT", "first:EVENT", "2026-12", java.sql.Date.valueOf("2026-12-21"));
            }
        }
    }
}
