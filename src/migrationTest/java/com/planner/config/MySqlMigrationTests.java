package com.planner.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.mysql.MySQLContainer;

import com.planner.SmartPlannerApplication;
import com.planner.notification.NotificationRepository;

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
                // 팀 하나만 되던 때의 자료. 회원 1·2는 팀 7에 있고 회원 3은 팀이 없다.
                var old = new JdbcTemplate(database);
                for (int id = 1; id <= 3; id++) {
                    old.update("insert into users (id, created_at, email, nickname, password_hash) values (?, now(), ?, ?, 'x')",
                            id, "m" + id + "@example.org", "회원" + id);
                }
                old.update("insert into teams (id, created_at, invite_code, name) values (7, now(), 'ABC234', '예전 팀')");
                old.update("insert into team_members (id, joined_at, team_id, user_id) values (1, now(), 7, 1), (2, now(), 7, 2)");
                for (Object[] row : new Object[][] { { 1, 1, false }, { 2, 1, true }, { 3, 2, false }, { 4, 3, false } }) {
                    old.update("insert into schedules (id, user_id, private_to_me, schedule_date, start_time, title)"
                            + " values (?, ?, ?, '2026-12-24', '09:00', '예전 일정')", row);
                }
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
                if (existingSchema) {
                    var moved = new JdbcTemplate(database);
                    assertThat(moved.queryForList("select concat(schedule_id, ':', team_id) from schedule_teams order by schedule_id",
                            String.class)).containsExactly("1:7", "3:7");
                    assertThat(moved.queryForObject("select count(*) from team_members", Integer.class)).isEqualTo(2);
                    // 이제 다른 팀에도 들어갈 수 있지만 같은 팀에 두 번 들어갈 수는 없다.
                    moved.update("insert into teams (id, created_at, invite_code, name) values (8, now(), 'ABC235', '새 팀')");
                    moved.update("insert into team_members (joined_at, team_id, user_id) values (now(), 8, 1)");
                    org.assertj.core.api.Assertions.assertThatThrownBy(() -> moved.update(
                            "insert into team_members (joined_at, team_id, user_id) values (now(), 8, 1)"))
                            .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
                    // 일정 요약의 날짜 계산은 H2에서 통과해도 MySQL에서 실패할 수 있어 여기서도 실행해 본다.
                    moved.update("insert into schedules (user_id, schedule_date, end_date, start_time, end_time, title) values"
                            + " (1, '2026-12-24', '2026-12-25', '22:00', '00:00', '0시에 끝남'),"
                            + " (2, '2026-12-23', '2026-12-25', '14:00', '10:00', '여행'),"
                            + " (3, '2026-12-24', null, '22:00', '07:00', '야간 근무')");
                    var notices = context.getBean(NotificationRepository.class);
                    var day = LocalDate.of(2026, 12, 25);
                    assertThat(notices.dueSummaries(day, true, 21 * 60, PageRequest.of(0, 10))).containsExactly(2L, 3L);
                    moved.update("insert into notifications (user_id, message, created_at, occurrence_date, summary_date)"
                            + " select id, '요약', now(), '2026-12-25', '2026-12-25' from users");
                    assertThat(notices.unreadForBell(1L, day)).isZero();
                    assertThat(notices.unreadForBell(2L, day)).isOne();
                    assertThat(notices.unreadForBell(3L, day)).isOne();
                }
                // 이끼풀 경제의 업적·출석 기록(금액 0)도 저장할 수 있어야 일정 추가가 실패하지 않는다.
                new JdbcTemplate(database).update("insert into spoon_entries (user_id, kind, amount, requested_amount, source_key, month_key, week_start, created_at) values (1, ?, 0, 0, ?, ?, ?, now())",
                        "EVENT", "first:EVENT", "2026-12", java.sql.Date.valueOf("2026-12-21"));
            }
        }
    }
}
