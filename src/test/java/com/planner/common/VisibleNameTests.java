package com.planner.common;

import static com.planner.support.TestAccounts.settingsHeaders;
import static com.planner.support.TestAccounts.HEADER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class VisibleNameTests {

    @Autowired
    private MockMvc mvc;

    private ResultActions postJson(MockHttpSession session, String path, String json) throws Exception {
        var request = post(path).session(session).header(HEADER, "fetch").contentType(MediaType.APPLICATION_JSON);
        if ("/api/labels".equals(path)) request.headers(settingsHeaders(mvc, session));
        return mvc.perform(request.content(json));
    }

    @Test
    void lettersRules() {
        assertThat(Letters.hasVisible("　  ​ㅤ⠀")).isFalse();
        assertThat(Letters.hasVisible("́")).isFalse();
        assertThat(Letters.hasVisible("☕")).isTrue();
        assertThat(Letters.hasVisible("팀")).isTrue();
        assertThat(Letters.clean("　휴가​ ")).isEqualTo("휴가");
        assertThat(Letters.clean("휴가")).isEqualTo("휴가");
        assertThat(Letters.clean("👨‍👩")).isEqualTo("👨‍👩");
    }

    @Test
    void blankLookingTeamNamesLabelsAndTitlesAreRefused() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "visible-me@example.com", "보임", "STUDENT", "SOLO");
        for (String blank : List.of("　", "ㅤ", "​", " ", " ​　 ")) {
            postJson(me, "/api/teams", "{\"name\":\"" + blank + "\"}").andExpect(status().isBadRequest());
            postJson(me, "/api/labels", "{\"name\":\"" + blank + "\",\"color\":\"blue\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("라벨 이름을 입력해 주세요."));
            postJson(me, "/api/schedules", "{\"date\":\"2030-05-06\",\"startTime\":\"10:00\",\"title\":\"" + blank + "\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("일정 제목을 입력해 주세요."));
        }
        postJson(me, "/api/labels", "{\"name\":\"☕\",\"color\":\"blue\"}").andExpect(status().isCreated());
        postJson(me, "/api/schedules", "{\"date\":\"2030-05-06\",\"startTime\":\"10:00\",\"title\":\"　회의​ \"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("회의"));
        postJson(me, "/api/teams", "{\"name\":\"　우리팀　\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.team.name").value("우리팀"));
    }

    @Test
    void anInvisibleCharacterNoLongerMakesTheSameNameLookDifferent() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "visible-preset@example.com", "휴가", "STUDENT", "SOLO");
        postJson(me, "/api/labels", "{\"name\":\"휴가​\",\"color\":\"blue\"}").andExpect(status().isCreated());
        postJson(me, "/api/labels", "{\"name\":\"휴가\",\"color\":\"green\"}").andExpect(status().isConflict());

        mvc.perform(put("/api/settings/situation").session(me).headers(settingsHeaders(mvc, me)).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"situation\":\"OFFICE_WORKER\",\"addPresetLabels\":true}"))
                .andExpect(status().isOk());
        String settings = mvc.perform(get("/api/settings").session(me).headers(settingsHeaders(mvc, me))).andReturn().getResponse().getContentAsString();
        List<String> names = JsonPath.read(settings, "$.labels[*].name");
        assertThat(names.stream().filter(n -> n.startsWith("휴가"))).containsExactly("휴가");
    }

    @Test
    void aPrivateScheduleIsAbsentFromTheTeamCalendar() throws Exception {
        MockHttpSession owner = TestAccounts.surveyed(mvc, "visible-d12-o@example.com", "주인", "STUDENT", "TEAM");
        MockHttpSession mate = TestAccounts.surveyed(mvc, "visible-d12-m@example.com", "팀원", "STUDENT", "TEAM");
        String team = postJson(owner, "/api/teams", "{\"name\":\"번호 팀\"}").andReturn().getResponse().getContentAsString();
        String code = JsonPath.read(team, "$.team.inviteCode");
        postJson(mate, "/api/teams/join", "{\"inviteCode\":\"" + code + "\"}").andExpect(status().isOk());
        postJson(owner, "/api/schedules", "{\"date\":\"2030-07-07\",\"startTime\":\"14:00\",\"title\":\"면접\",\"privateToMe\":true}")
                .andExpect(status().isCreated());

        mvc.perform(get("/api/teams/calendar").param("month", "2030-07").session(mate))
                .andExpect(jsonPath("$.members[0].schedules").isEmpty());
        mvc.perform(get("/api/teams/calendar").param("month", "2030-07").session(owner))
                .andExpect(jsonPath("$.members[0].schedules").isEmpty());
        mvc.perform(get("/api/calendar").param("month", "2030-07").session(owner))
                .andExpect(jsonPath("$.schedules[0].title").value("면접"))
                .andExpect(jsonPath("$.schedules[0].id").isNumber());
    }

}
