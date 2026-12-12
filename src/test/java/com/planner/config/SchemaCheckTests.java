// ====================================================================================
// 이 파일 한눈에 보기: SchemaCheckTests.java
// ====================================================================================
// [한마디로]
// 서버가 켜질 때 DB 의 표 모양을 점검하는 SchemaCheck.java 가 약속대로 일하는지 확인하는
// 자동 테스트예요. 독립 리뷰 B4 에서 나온 점검이라서 꼬리표를 남겨 뒀어요.
//
// [테스트가 뭐예요]
// 코드가 약속대로 움직이는지 자동으로 확인하는 코드예요. 식당으로 치면, 문을 열기 전에
// 가짜 손님을 보내서 주문이 제대로 처리되는지 미리 점검하는 것과 같아요.
//
// [이 파일이 확인하는 것]
// - 엔티티(장부 한 줄을 옮긴 카드)가 기대하는 표, 열, 색인, 중복 금지 키를 제대로 읽어 내요.
// - 테스트용 DB 에는 빠진 것이 없다고 나와요.
// - 일부러 덜 만든 DB 에서는 빠진 것을 모두, 오류 기록 한 줄에 적어요.
// - DB 를 읽지 못해도 서버가 켜지는 것을 막지 않아요.
//
// [돌려 보는 법]
// IntelliJ 에서 이 파일을 열고, 클래스 이름 왼쪽의 초록색 세모를 누르면 돼요.
// 초록색 체크가 뜨면 통과, 빨간색이 뜨면 약속이 깨진 거예요.
//
// [테스트 하나를 읽는 법]
// 준비(필요한 것을 만들어 둠) → 실행(점검을 해 봄) → 확인(결과가 약속과 같은지 봄) 순서예요.
//
// [이 파일에 나오는 낯선 말]
// - 색인(index): 책 뒤의 찾아보기처럼, 표에서 원하는 줄을 빨리 찾게 해 주는 목록이에요.
// - 중복 금지 키(unique key): 같은 값이 두 줄 들어가지 못하게 막는 장치예요.
// - H2: 테스트할 때만 잠깐 쓰는 가벼운 DB 예요. 테스트가 끝나면 사라져요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.config 폴더(패키지)에 있어요. 서버의 설정과 준비 작업을 모아 둔 곳이에요.
package com.planner.config;

// [가져오기(import)]
// - assertThat: "결과가 이래야 한다"고 확인하는 도구(AssertJ)예요. 다르면 테스트가 실패해요.
// - Connection, Statement: DB 에 연결하고 SQL(DB 에 말하는 언어)을 보내는 자바 기본 도구
// - DataSource: DB 에 연결하는 길이에요.
// - @Test, @ExtendWith: 테스트 도구(JUnit)의 이름표
// - org.springframework.boot.test.*: 스프링을 테스트용으로 켜 주는 이름표와 도구
// - DriverManagerDataSource: 주소만 알려 주면 DB 에 연결해 주는 간단한 도구
// - ExpectedTable: SchemaCheck 가 "엔티티가 기대하는 표 하나"를 담는 칸 묶음이에요.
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
//
// 위에 붙은 이름표(어노테이션)를 하나씩 풀어 볼게요.
// - @SpringBootTest: 테스트할 때 스프링을 통째로 켜 달라는 이름표예요. 서버가 진짜로 켜질 때와 같은 준비를 해요.
// - @AutoConfigureMockMvc: 가짜 요청 도구(MockMvc)를 준비해 달라는 이름표예요. 이 파일은 쓰지 않지만 다른 테스트와 같은 설정으로 맞춰 둔 것이에요.
// - @AutoConfigureTestDatabase: 진짜 DB 대신 임시 DB(H2)를 쓰라는 이름표예요.
// - @ExtendWith(OutputCaptureExtension.class): 테스트 중에 서버가 남기는 기록(로그)을 붙잡아서 아래에서 읽을 수 있게 해요.
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
@ExtendWith(OutputCaptureExtension.class)
class SchemaCheckTests {

    // 점검하는 쪽(SchemaCheck)이에요. @Autowired 는 "스프링이 만들어 둔 것을 여기에 넣어 달라"는 이름표예요.
    @Autowired
    private SchemaCheck schemaCheck;

    // 테스트용 임시 DB(H2)에 연결하는 길이에요. 스프링이 넣어 줘요.
    @Autowired
    private DataSource dataSource;

    // 도우미 메서드예요. 엔티티가 기대하는 표들을 "표 이름 → 표 정보"로 찾기 쉽게 정리해 돌려줘요.
    // (문법) stream 은 목록을 하나씩 흘려보내는 도구이고, toMap 은 이름표와 값을 짝지은 상자(Map)로 모아요.
    // Function.identity() 는 "값은 그 항목 자체를 그대로 쓴다"는 뜻이에요.
    private Map<String, ExpectedTable> expectedByName() {
        return schemaCheck.expectedTables().stream().collect(Collectors.toMap(ExpectedTable::name, Function.identity()));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 엔티티가 기대하는 것을 제대로 읽어 낸다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 엔티티 정보에서 최근에 더한 열·색인·표와, 동시 요청을 막는 데 기대는
    // 중복 금지 키를 모두 읽어 낸다.
    // [왜 이 테스트가 있나요] 읽어 내는 쪽이 하나라도 빠뜨리면, 실제 DB 에 그것이 없어도 점검이
    // 조용히 지나가 버려요.
    // [따라가 보기] 1) 기대하는 표들을 이름으로 정리 2) 표 이름들이 다 있는지 확인
    // 3) 열, 색인, 중복 금지 키가 기대한 대로인지 확인
    @Test
    void knowsWhatTheEntitiesExpect() {
        // 준비. 엔티티가 기대하는 표들을 이름으로 찾을 수 있게 정리해요.
        Map<String, ExpectedTable> tables = expectedByName();
        // 확인 1. 아래 이름의 표가 모두 들어 있어야 해요. containsKeys 는 "이 이름표들이 다 있다"는 확인이에요.
        assertThat(tables).containsKeys("users", "schedules", "notifications", "team_members", "teams", "labels",
                "day_labels", "preset_copies", "preset_recommend_items", "recommend_categories", "recommend_items",
                "preset_interview_questions", "interview_questions", "goals");
        // 확인 2. 일정의 판 번호와 회원의 로그인 판 번호, 기기 저장용 키를 담는 열이 필요해요.
        assertThat(tables.get("schedules").columns()).contains("revision");
        assertThat(tables.get("users").columns()).contains("session_version", "local_key");
        // 확인 3. 색인도 기대 목록에 있어야 해요.
        // (문법) anySatisfy 는 "목록 중 하나라도 이 조건을 만족하면 된다", index -> ... 는 람다예요.
        assertThat(tables.get("schedules").indexes())
                .anySatisfy(index -> assertThat(index.name()).isEqualTo("idx_schedules_user_date"));
        // 알림과 팀 가입자 표의 색인도 같은 방식으로 확인해요. (위의 일정 표와 같아요.)
        assertThat(tables.get("notifications").indexes())
                .anySatisfy(index -> assertThat(index.name()).isEqualTo("idx_notifications_user"));
        assertThat(tables.get("team_members").indexes())
                .anySatisfy(index -> assertThat(index.name()).isEqualTo("idx_team_members_team"));
        // 확인 4. 중복 금지 키. 아래 두 방식의 표시가 모두 읽혀야 해요.
        // @Column(unique = true) 와 @Table(uniqueConstraints = ...) 둘 다
        // (문법) Set.of("user_id", "name") 은 "이 열들을 묶어서 겹치지 않게 한다"는 뜻이에요.
        assertThat(tables.get("users").uniqueKeys()).contains(Set.of("email"));
        assertThat(tables.get("team_members").uniqueKeys()).contains(Set.of("user_id"));
        assertThat(tables.get("teams").uniqueKeys()).contains(Set.of("invite_code"));
        assertThat(tables.get("labels").uniqueKeys()).contains(Set.of("user_id", "name"));
        assertThat(tables.get("day_labels").uniqueKeys()).contains(Set.of("user_id", "label_date"));
    }

    // ------------------------------------------------------------------------------
    // 테스트: 테스트용 DB 에는 빠진 것이 없다
    // ------------------------------------------------------------------------------
    // [지키는 약속] 엔티티대로 만들어진 DB 에서는 빠진 것이 없고, 오류 기록도 남지 않는다.
    // [왜 이 테스트가 있나요] 멀쩡한 DB 를 "빠졌다"고 잘못 알리는 점검은 쓸모가 없어서,
    // 정상일 때 조용한지 따로 확인해요.
    // [따라가 보기] 1) 빠진 것 찾기 → 빈 목록 2) 점검하고 기록 남기기 → 빈 목록 3) 기록에 "없는 것" 글이 없음
    @Test
    void theTestDatabaseHasEverything(CapturedOutput output) throws Exception {
        // 빠진 것을 찾은 결과가 null(비교 불가)이 아니고, 비어 있어야 해요. 비었다는 건 다 있다는 뜻이에요.
        assertThat(schemaCheck.findMissing(dataSource)).isNotNull().isEmpty();
        // 점검 전체(찾기 + 기록 남기기)를 해도 빠진 것이 없어야 해요.
        assertThat(schemaCheck.report(dataSource)).isEmpty();
        // output 은 위에서 붙잡은 서버 기록이에요. 정상 안내 글은 있고, 오류 글은 없어야 해요.
        assertThat(output).contains("DB 모양 확인: 엔티티가 기대하는 표").doesNotContain("DB 에 없는 것");
    }

    // 일부러 덜 만든 DB: users 에 session_version, local_key와 email 중복 금지가 없고, schedules 에 revision 과 색인이 없어요.
    // team_members 는 이름이 다른 색인으로 같은 것을 갖추었다 (이름이 달라도 있는 것으로 본다)
    //
    // [지키는 약속] 빠진 것을 모두 찾아내고, 오류 기록 한 줄에 모아서 적는다.
    // [왜 이 테스트가 있나요] 빠진 것이 흩어진 여러 줄로 나오면 놓치기 쉽고, 이름만 다른 같은 색인을
    // 빠졌다고 잘못 알리면 헛걸음을 하게 돼요.
    // [따라가 보기] 1) 덜 만든 임시 DB 를 하나 더 만든다 2) 점검한다 3) 빠진 것이 목록에 있는지 본다
    // 4) 오류 기록이 한 줄뿐인지 본다
    @Test
    void listsEverythingMissingInOneErrorLine(CapturedOutput output) throws Exception {
        // 준비. 이름이 매번 다른 임시 DB(H2)를 하나 더 만들어요. UUID 는 겹치지 않는 긴 무작위 글자예요.
        DriverManagerDataSource other = new DriverManagerDataSource(
                "jdbc:h2:mem:schema-check-" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1");
        // (문법) try (...) 는 괄호 안에서 연 것(DB 연결)을 일이 끝나면 자동으로 닫아 줘요.
        // 아래 sql.execute 는 SQL 문장을 DB 에 보내서 일부러 덜 갖춘 표들을 만들어요.
        try (Connection connection = other.getConnection(); Statement sql = connection.createStatement()) {
            sql.execute("create table users (id bigint primary key, email varchar(100))");
            // 표 만들기와 색인 만들기 SQL 이에요. 아래에서 빠진 것과 갖춘 것이 어떻게 나뉘는지 비교해요.
            // users 에 email 은 있지만 중복 금지가 없고, team_members 는 이름만 다른 색인으로 같은 것을 갖췄어요.
            sql.execute("create table schedules (id bigint primary key, user_id bigint, schedule_date date)");
            sql.execute("create table team_members (id bigint primary key, team_id bigint, user_id bigint)");
            sql.execute("create unique index some_other_name on team_members (user_id)");
            sql.execute("create index another_name on team_members (team_id)");
        }

        // 실행. 덜 만든 DB 를 점검해서 빠진 것의 목록을 받아요.
        List<String> missing = schemaCheck.report(other);

        // 확인 1. 아래 빠진 것들이 목록에 모두 있어야 해요.
        assertThat(missing).contains("열 users.session_version", "열 users.local_key", "중복 금지 키 users(email)", "열 schedules.revision",
                "색인 schedules.idx_schedules_user_date(user_id, schedule_date)", "표 goals", "표 notifications",
                "표 preset_copies", "표 interview_questions");
        // 확인 2. 갖춘 것은 빠졌다고 적히면 안 돼요. team_members 는 이름만 다른 색인이 있으니 있는 것으로 봐요.
        assertThat(missing).doesNotContain("표 users", "열 users.email", "표 team_members",
                "중복 금지 키 team_members(user_id)", "색인 team_members.idx_team_members_team(team_id)");
        // 한 줄에 다 적는다
        // 확인 3. 기록에서 "DB 에 없는 것" 이 들어간 줄만 골라요. (문법) filter 는 조건에 맞는 것만 남겨요.
        List<String> errorLines = output.getOut().lines().filter(line -> line.contains("DB 에 없는 것")).toList();
        // 그런 줄은 정확히 하나여야 하고, 그 줄이 ERROR(오류) 등급이며 빠진 것들을 모두 담아야 해요.
        assertThat(errorLines).hasSize(1);
        assertThat(errorLines.get(0)).contains("ERROR").contains("열 schedules.revision").contains("표 goals")
                .contains("중복 금지 키 users(email)");
    }

    // DB 를 읽지 못해도 예외를 밖으로 던지지 않는다 (서버가 켜지는 것을 막지 않는다)
    //
    // [지키는 약속] 읽을 수 없는 DB 를 만나면 예외 대신 null 을 돌려주고, 경고 기록만 남긴다.
    // [왜 이 테스트가 있나요] 점검이 실패했다고 서버가 아예 켜지지 않으면, 점검 때문에 사이트가 멈춰요.
    // [따라가 보기] 1) 주소가 엉터리인 DB 를 만든다 2) 점검한다 3) null 이 오고, 경고 기록이 남는다
    @Test
    void neverThrowsWhenTheDatabaseCannotBeRead(CapturedOutput output) {
        // 준비. 이런 DB 는 세상에 없어서 연결하는 순간 실패해요.
        DriverManagerDataSource broken = new DriverManagerDataSource("jdbc:nothing-here:test");
        // 확인. 예외가 밖으로 나오지 않고 null("확인하지 못함")이 돌아와요. 경고 글도 기록에 남아요.
        assertThat(schemaCheck.report(broken)).isNull();
        assertThat(output).contains("DB 모양 확인을 하지 못했습니다");
    }

}
