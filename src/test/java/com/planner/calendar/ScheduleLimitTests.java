package com.planner.calendar;

import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.support.TestAccounts;
import com.planner.support.Together;

// 독립 리뷰 F6: 일정을 끝없이 넣을 수 있었고, 회원 번호로 일정을 찾는 색인이 없어서 달력을 열 때마다 표 전체를 읽었다.
// VocaMaster 와 같이 쓰는 MySQL 이 느려질 수 있다. 하루 50개·모두 5000개로 막고, 색인을 건다
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class ScheduleLimitTests {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CalendarService calendarService;

    @Autowired
    private ScheduleRepository scheduleRepository;

    @Autowired
    private DataSource dataSource;

    private long userIdOf(MockHttpSession session) throws Exception {
        String body = mvc.perform(get("/api/auth/me").session(session)).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions add(MockHttpSession session, String date, String title) throws Exception {
        return mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\":\"" + date + "\",\"startTime\":\"10:00\",\"title\":\"" + title + "\"}"));
    }

    @Test
    void aDayHoldsAtMostFiftySchedules() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "limit-day@example.com", "많이", "STUDENT", "SOLO");
        for (int i = 0; i < Schedule.MAX_PER_DAY; i++) {
            add(session, "2030-05-05", "일정" + i).andExpect(status().isCreated());
        }
        add(session, "2030-05-05", "넘침")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("하루에 일정은 50개까지 넣을 수 있어요."));

        // 다른 날은 된다. 그 일정을 꽉 찬 날로 옮기는 것은 안 되고, 제자리에서 고치는 것은 된다
        String created = add(session, "2030-05-06", "다른 날").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(created, "$.id")).longValue();
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-05-05\",\"startTime\":\"10:00\",\"title\":\"옮김\",\"privateToMe\":false,\"revision\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("하루에 일정은 50개까지 넣을 수 있어요."));
        mvc.perform(put("/api/schedules/" + id).session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-05-06\",\"startTime\":\"11:00\",\"title\":\"제자리\",\"privateToMe\":false,\"revision\":0}"))
                .andExpect(status().isOk());
    }

    // 같은 순간에 여러 개를 넣어도 회원 줄을 잠그고 차례로 세므로 50개를 넘지 않는다
    @Test
    void parallelAddsCannotGoOverTheDailyLimit() throws Exception {
        long userId = userIdOf(TestAccounts.surveyed(mvc, "limit-race@example.com", "동시", "STUDENT", "SOLO"));
        LocalDate day = LocalDate.of(2030, 6, 6);
        for (int i = 0; i < Schedule.MAX_PER_DAY - 5; i++) {
            calendarService.createSchedule(userId, new ScheduleInput(day, LocalTime.of(9, 0), null, "미리" + i, null, false),
                    null);
        }
        List<Callable<Object>> jobs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            String title = "동시" + i;
            jobs.add(() -> calendarService.createSchedule(userId,
                    new ScheduleInput(day, LocalTime.of(9, 0), null, title, null, false), null));
        }
        List<Object> results = Together.run(jobs);

        assertThat(results.stream().filter(r -> r instanceof CalendarService.Created).count()).isEqualTo(5);
        assertThat(results.stream().filter(r -> r instanceof CalendarRuleException).count()).isEqualTo(5);
        assertThat(scheduleRepository.countByUserIdAndScheduleDate(userId, day)).isEqualTo(Schedule.MAX_PER_DAY);
    }

    @Test
    void anAccountHoldsAtMostFiveThousandSchedules() throws Exception {
        MockHttpSession session = TestAccounts.surveyed(mvc, "limit-total@example.com", "전부", "STUDENT", "SOLO");
        long userId = userIdOf(session);
        List<Schedule> many = new ArrayList<>();
        for (int i = 0; i < Schedule.MAX_PER_USER; i++) {
            many.add(new Schedule(userId, LocalDate.of(2040, 1, 1).plusDays(i / 40), LocalTime.of(8, 0), null, "옛" + i,
                    null, false));
        }
        scheduleRepository.saveAll(many);

        add(session, "2041-01-01", "하나 더")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("일정은 모두 5000개까지 넣을 수 있어요. 지난 일정을 지운 뒤 넣어 주세요."));
    }

    // 운영 DB 에는 ddl-auto 가 만들어 주는 색인이다. 테스트용 DB 에도 같은 이름으로 생기는지 본다
    @Test
    void theLookupIndexesExist() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            assertThat(indexNames(meta, "SCHEDULES")).contains("IDX_SCHEDULES_USER_DATE", "IDX_SCHEDULES_REMIND");
            assertThat(indexNames(meta, "NOTIFICATIONS")).contains("IDX_NOTIFICATIONS_USER_READ");
            assertThat(indexNames(meta, "TEAM_MEMBERS")).contains("IDX_TEAM_MEMBERS_TEAM");
        }
    }

    private static Set<String> indexNames(DatabaseMetaData meta, String table) throws Exception {
        Set<String> names = new HashSet<>();
        try (ResultSet rs = meta.getIndexInfo(null, null, table, false, false)) {
            while (rs.next()) {
                String name = rs.getString("INDEX_NAME");
                if (name != null) {
                    names.add(name.toUpperCase(Locale.ROOT));
                }
            }
        }
        return names;
    }

}
