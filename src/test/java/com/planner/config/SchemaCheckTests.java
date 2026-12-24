package com.planner.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import com.planner.config.SchemaCheck.ExpectedTable;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
@ExtendWith(OutputCaptureExtension.class)
class SchemaCheckTests {

    @Autowired
    private SchemaCheck schemaCheck;

    @Autowired
    private DataSource dataSource;

    private Map<String, ExpectedTable> expectedByName() {
        return schemaCheck.expectedTables().stream().collect(Collectors.toMap(ExpectedTable::name, Function.identity()));
    }

    @Test
    void knowsWhatTheEntitiesExpect() {
        Map<String, ExpectedTable> tables = expectedByName();
        assertThat(tables).containsKeys("users", "schedules", "notifications", "team_members", "teams", "labels",
                "day_labels", "preset_copies", "preset_recommend_items", "recommend_categories", "recommend_items",
                "preset_interview_questions", "interview_questions", "goals");
        assertThat(tables.get("schedules").columns()).contains("revision");
        assertThat(tables.get("users").columns()).contains("session_version", "local_key");
        assertThat(tables.get("schedules").indexes())
                .anySatisfy(index -> assertThat(index.name()).isEqualTo("idx_schedules_user_date"));
        assertThat(tables.get("notifications").indexes())
                .anySatisfy(index -> assertThat(index.name()).isEqualTo("idx_notifications_user"));
        assertThat(tables.get("team_members").indexes())
                .anySatisfy(index -> assertThat(index.name()).isEqualTo("idx_team_members_team"));
        assertThat(tables.get("users").uniqueKeys()).contains(Set.of("email"));
        assertThat(tables.get("team_members").uniqueKeys()).contains(Set.of("team_id", "user_id")).doesNotContain(Set.of("user_id"));
        assertThat(tables.get("teams").uniqueKeys()).contains(Set.of("invite_code"));
        assertThat(tables.get("labels").uniqueKeys()).contains(Set.of("user_id", "name"));
        assertThat(tables.get("day_labels").uniqueKeys()).contains(Set.of("user_id", "label_date"));
    }

    @Test
    void theTestDatabaseHasEverything(CapturedOutput output) throws Exception {
        assertThat(schemaCheck.findMissing(dataSource)).isNotNull().isEmpty();
        assertThat(schemaCheck.report(dataSource)).isEmpty();
        assertThat(output).contains("DB 모양 확인: 엔티티가 기대하는 표").doesNotContain("DB 에 없는 것");
    }

    @Test
    void listsEverythingMissingInOneErrorLine(CapturedOutput output) throws Exception {
        DriverManagerDataSource other = new DriverManagerDataSource(
                "jdbc:h2:mem:schema-check-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        try (Connection connection = other.getConnection(); Statement sql = connection.createStatement()) {
            sql.execute("create table users (id bigint primary key, email varchar(100))");
            sql.execute("create table schedules (id bigint primary key, user_id bigint, schedule_date date)");
            sql.execute("create table team_members (id bigint primary key, team_id bigint, user_id bigint)");
            sql.execute("create unique index some_other_name on team_members (user_id)");
            sql.execute("create index another_name on team_members (team_id)");
        }

        List<String> missing = schemaCheck.report(other);

        assertThat(missing).contains("열 users.session_version", "열 users.local_key", "중복 금지 키 users(email)", "열 schedules.revision",
                "색인 schedules.idx_schedules_user_date(user_id, schedule_date)", "표 goals", "표 notifications",
                "표 preset_copies", "표 interview_questions");
        assertThat(missing).doesNotContain("표 users", "열 users.email", "표 team_members",
                "중복 금지 키 team_members(user_id)", "색인 team_members.idx_team_members_team(team_id)");
        List<String> errorLines = output.getOut().lines().filter(line -> line.contains("DB 에 없는 것")).toList();
        assertThat(errorLines).hasSize(1);
        assertThat(errorLines.get(0)).contains("ERROR").contains("열 schedules.revision").contains("표 goals")
                .contains("중복 금지 키 users(email)");
    }

    @Test
    void neverThrowsWhenTheDatabaseCannotBeRead(CapturedOutput output) {
        DriverManagerDataSource broken = new DriverManagerDataSource("jdbc:nothing-here:test");
        assertThat(schemaCheck.report(broken)).isNull();
        assertThat(output).contains("DB 모양 확인을 하지 못했습니다");
    }

}
