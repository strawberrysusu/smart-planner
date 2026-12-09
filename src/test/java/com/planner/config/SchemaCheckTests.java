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

// 서버가 켜질 때 DB 표 모양을 엔티티와 맞춰 보는 확인 (독립 리뷰 B4).
// 테스트 DB(H2)는 매번 엔티티대로 새로 만들어지므로 빠진 것이 없어야 하고, 일부러 덜 만든 다른 DB 에서는 빠진 것을 모두 적어야 한다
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

    // 엔티티 정보에서 최근에 더한 열·색인·표와, 동시 요청을 막는 데 기대는 중복 금지 키를 모두 읽어 낸다
    @Test
    void knowsWhatTheEntitiesExpect() {
        Map<String, ExpectedTable> tables = expectedByName();
        assertThat(tables).containsKeys("users", "schedules", "notifications", "team_members", "teams", "labels",
                "day_labels", "preset_copies", "preset_recommend_items", "recommend_categories", "recommend_items",
                "preset_interview_questions", "interview_questions", "goals");
        assertThat(tables.get("schedules").columns()).contains("revision");
        assertThat(tables.get("users").columns()).contains("session_version");
        assertThat(tables.get("schedules").indexes())
                .anySatisfy(index -> assertThat(index.name()).isEqualTo("idx_schedules_user_date"));
        assertThat(tables.get("notifications").indexes())
                .anySatisfy(index -> assertThat(index.name()).isEqualTo("idx_notifications_user"));
        assertThat(tables.get("team_members").indexes())
                .anySatisfy(index -> assertThat(index.name()).isEqualTo("idx_team_members_team"));
        // @Column(unique = true) 와 @Table(uniqueConstraints = ...) 둘 다
        assertThat(tables.get("users").uniqueKeys()).contains(Set.of("email"));
        assertThat(tables.get("team_members").uniqueKeys()).contains(Set.of("user_id"));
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

    // 일부러 덜 만든 DB: users 에 session_version 과 email 중복 금지가 없고, schedules 에 revision 과 색인이 없고, 다른 표는 아예 없다.
    // team_members 는 이름이 다른 색인으로 같은 것을 갖추었다 (이름이 달라도 있는 것으로 본다)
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

        assertThat(missing).contains("열 users.session_version", "중복 금지 키 users(email)", "열 schedules.revision",
                "색인 schedules.idx_schedules_user_date(user_id, schedule_date)", "표 goals", "표 notifications",
                "표 preset_copies", "표 interview_questions");
        assertThat(missing).doesNotContain("표 users", "열 users.email", "표 team_members",
                "중복 금지 키 team_members(user_id)", "색인 team_members.idx_team_members_team(team_id)");
        // 한 줄에 다 적는다
        List<String> errorLines = output.getOut().lines().filter(line -> line.contains("DB 에 없는 것")).toList();
        assertThat(errorLines).hasSize(1);
        assertThat(errorLines.get(0)).contains("ERROR").contains("열 schedules.revision").contains("표 goals")
                .contains("중복 금지 키 users(email)");
    }

    // DB 를 읽지 못해도 예외를 밖으로 던지지 않는다 (서버가 켜지는 것을 막지 않는다)
    @Test
    void neverThrowsWhenTheDatabaseCannotBeRead(CapturedOutput output) {
        DriverManagerDataSource broken = new DriverManagerDataSource("jdbc:nothing-here:test");
        assertThat(schemaCheck.report(broken)).isNull();
        assertThat(output).contains("DB 모양 확인을 하지 못했습니다");
    }

}
