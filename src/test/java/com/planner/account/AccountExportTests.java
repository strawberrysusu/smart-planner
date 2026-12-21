package com.planner.account;

import static com.planner.support.TestAccounts.HEADER;
import static com.planner.support.TestAccounts.settingsHeaders;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;
import com.planner.auth.LoginSession;
import com.planner.support.TestAccounts;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class AccountExportTests {

    @Autowired
    private MockMvc mvc;

    private void seed(MockHttpSession session, String prefix, String title) throws Exception {
        var headers = settingsHeaders(mvc, session);
        mvc.perform(put("/api/settings/timezone").session(session).headers(headers).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"timezone\":\"America/New_York\"}"))
                .andExpect(status().isOk());

        String calendar = mvc.perform(get("/api/calendar").session(session).param("month", "2030-12"))
                .andReturn().getResponse().getContentAsString();
        long labelId = ((Number) JsonPath.read(calendar, "$.labels[0].id")).longValue();
        mvc.perform(put("/api/day-labels/2030-12-05").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"labelId\":" + labelId + ",\"previousLabelId\":0}"))
                .andExpect(status().isOk());

        String active = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-05\",\"startTime\":\"09:00\",\"endTime\":\"10:00\","
                                + "\"title\":\"" + jsonText(title) + "\",\"memo\":\"내 메모\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long activeId = ((Number) JsonPath.read(active, "$.id")).longValue();
        String trashed = mvc.perform(post("/api/schedules").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-06\",\"startTime\":\"11:00\",\"title\":\"휴지통 일정\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long trashedId = ((Number) JsonPath.read(trashed, "$.id")).longValue();
        mvc.perform(delete("/api/schedules/" + trashedId).session(session).header(HEADER, "fetch")
                        .param("revision", "0"))
                .andExpect(status().isNoContent());

        mvc.perform(post("/api/tasks/lists").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + prefix + "-list\",\"title\":\"내보내기 목록\",\"color\":\"primary\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/tasks").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"" + prefix + "-task\",\"listId\":\"" + prefix + "-list\","
                                + "\"title\":\"내보내기 할 일\",\"notes\":\"메모\",\"dueDate\":\"2030-12-07\","
                                + "\"layer\":\"focus\",\"spoons\":1.5,\"completed\":false,\"starred\":true,"
                                + "\"createdAt\":1700000001,\"subtasks\":[{\"id\":\"st-1\",\"title\":\"초안\","
                                + "\"completed\":false}]}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/goals").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"내보내기 목표\",\"targetDate\":\"2030-12-31\","
                                + "\"requestId\":\"" + prefix + "-goal-request\"}"))
                .andExpect(status().isCreated());
        mvc.perform(put("/api/tasks/lists/" + prefix + "-list/share").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shared\":true}"))
                .andExpect(status().isOk());
        mvc.perform(put("/api/goals/share").session(session).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"shared\":true}"))
                .andExpect(status().isOk());
    }

    @Test
    void exportsOwnSchedulesTasksGoalsAndSettingsAsJson() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "export-json@example.com", "보내기", "STUDENT", "SOLO");
        MockHttpSession other = TestAccounts.surveyed(mvc, "export-other@example.com", "남", "STUDENT", "SOLO");
        mvc.perform(post("/api/schedules").session(other).header(HEADER, "fetch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2030-12-05\",\"startTime\":\"12:00\",\"title\":\"남의 일정\"}"))
                .andExpect(status().isCreated());
        seed(me, "exp", "여행, 계획");

        var result = mvc.perform(get("/api/account/export").session(me).headers(settingsHeaders(mvc, me)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("attachment; filename=\"pentask-export-")))
                .andExpect(jsonPath("$.formatVersion").value("2"))
                .andExpect(jsonPath("$.account.email").value("export-json@example.com"))
                .andExpect(jsonPath("$.account.timezone").value("America/New_York"))
                .andExpect(jsonPath("$.account.goalsShared").value(true))
                .andExpect(jsonPath("$.settings.timezone").value("America/New_York"))
                .andExpect(jsonPath("$.settings.goalsShared").value(true))
                .andExpect(jsonPath("$.settings.dayLabels[0].date").value("2030-12-05"))
                .andExpect(jsonPath("$.schedules.length()").value(2))
                .andExpect(jsonPath("$.schedules[0].allDay").value(false))
                .andExpect(jsonPath("$.taskLists[0].id").value("exp-list"))
                .andExpect(jsonPath("$.taskLists[0].shared").value(true))
                .andExpect(jsonPath("$.tasks[0].id").value("exp-task"))
                .andExpect(jsonPath("$.tasks[0].subtasks[0].title").value("초안"))
                .andExpect(jsonPath("$.goals[0].title").value("내보내기 목표"))
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).contains("여행, 계획").contains("휴지통 일정").contains("내 메모")
                .doesNotContain("남의 일정").doesNotContain("passwordHash").doesNotContain("$2")
                .doesNotContain("localKey").doesNotContain("google");
        assertThat(JsonPath.<java.util.List<String>>read(body, "$.schedules[*].title"))
                .contains("여행, 계획", "휴지통 일정");
        assertThat(JsonPath.<java.util.List<java.util.Map<String, Object>>>read(body, "$.schedules"))
                .anySatisfy(row -> assertThat(row.get("deletedAt")).isNotNull());
    }

    @Test
    void exportsCsvZipArchiveWithEscapedValues() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "export-csv@example.com", "씨에스", "STUDENT", "SOLO");
        seed(me, "csv", "여행, \"계획\"");

        MvcResult result = mvc.perform(get("/api/account/export").param("format", "CSV")
                        .session(me).headers(settingsHeaders(mvc, me)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.startsWith("application/zip")))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString(".zip\"")))
                .andReturn();
        Map<String, String> entries = unzip(result.getResponse().getContentAsByteArray());
        assertThat(entries).containsKeys("account.csv", "settings.csv", "labels.csv", "day-labels.csv",
                "schedules.csv", "task-lists.csv", "tasks.csv", "goals.csv");
        assertThat(entries.get("account.csv")).contains("export-csv@example.com").contains("America/New_York")
                .contains("emailNotify,goalsShared,createdAt").contains(",true,");
        assertThat(entries.get("settings.csv")).contains("timezone,emailNotify,situation,useType,goalsShared")
                .contains(",true\n");
        assertThat(entries.get("labels.csv")).contains("name,color,sortOrder");
        assertThat(entries.get("day-labels.csv")).contains("2030-12-05");
        assertThat(entries.get("schedules.csv")).contains("deletedAt,allDay").contains("\"여행, \"\"계획\"\"\"").contains("휴지통 일정");
        assertThat(entries.get("task-lists.csv")).contains("id,title,color,createdAt,shared")
                .contains("csv-list").contains(",true\n");
        assertThat(entries.get("tasks.csv")).contains("내보내기 할 일").contains("초안");
        assertThat(entries.get("goals.csv")).contains("내보내기 목표");
    }

    @Test
    void exportRequiresFreshReauthAndRejectsUnknownFormat() throws Exception {
        MockHttpSession me = TestAccounts.surveyed(mvc, "export-guard@example.com", "문지기", "STUDENT", "SOLO");
        mvc.perform(get("/api/account/export")).andExpect(status().isUnauthorized());
        String user = me.getAttribute(LoginSession.USER_ID).toString();
        mvc.perform(get("/api/account/export").session(me).header("X-Planner-User", user))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("REAUTH_REQUIRED"));
        mvc.perform(get("/api/account/export").session(me).headers(settingsHeaders(mvc, me)).param("format", "xml"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[0].field").value("format"));
    }

    private static String jsonText(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static Map<String, String> unzip(byte[] archive) throws Exception {
        Map<String, String> entries = new LinkedHashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                entries.put(entry.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return entries;
    }

}
