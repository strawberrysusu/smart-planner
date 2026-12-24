package com.planner.calendar.repeat;

import static com.planner.support.TestAccounts.settingsHeaders;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.support.TestAccounts;
import com.planner.user.UserRepository;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureTestDatabase
class RepeatOccurrenceApiTests {
    private static final String SERIES = "/api/schedules/series";
    private static final String REPEAT = "/api/calendar/repeat/{id}";
    private static final String EDIT = REPEAT + "/edit";
    private static final Map<String, Object> SUBMIT = label("서류 제출", "purple");
    private static final Map<String, Object> REVIEW = label("검토", "blue");
    @Autowired MockMvc mvc;
    @Autowired JsonMapper mapper;
    @Autowired UserRepository users;
    @Autowired ScheduleRepository schedules;
    MockHttpSession session;
    Long owner;

    static String key() { return UUID.randomUUID().toString(); }

    @BeforeEach void login() throws Exception {
        String email = key() + "@example.test";
        session = TestAccounts.surveyed(mvc, email, "회원", "STUDENT", "SOLO");
        owner = users.findByEmail(email).orElseThrow().getId();
    }

    private DocumentContext call(MockHttpServletRequestBuilder request, Object body, int expected) throws Exception {
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
        var result = mvc.perform(request.session(session).header(TestAccounts.HEADER, "fetch"))
                .andExpect(status().is(expected)).andReturn().getResponse();
        return expected == 204 ? null : JsonPath.parse(result.getContentAsString(StandardCharsets.UTF_8));
    }

    private DocumentContext month(String month) throws Exception {
        return call(get("/api/calendar").param("month", month), null, 200);
    }

    private List<Schedule> rows() {
        return schedules.findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(owner,
                LocalDate.of(2032, 1, 1), LocalDate.of(2032, 12, 31));
    }

    private static Map<String, Object> label(String name, String color) {
        return Map.of("labelId", -1, "customName", name, "customColor", color);
    }

    private static Map<String, Object> fields(String date) {
        var fields = new HashMap<String, Object>();
        fields.put("date", date);
        fields.put("endDate", LocalDate.parse(date).plusDays(1).toString());
        fields.put("startTime", "22:00");
        fields.put("endTime", "07:00");
        fields.put("title", "마감 일정");
        fields.put("remindMinutes", 60);
        fields.put("privateToMe", true);
        fields.put("memo", "원본 메모");
        fields.put("memoShared", false);
        fields.put("address", "서울 1층");
        fields.put("meetingUrl", "https://example.test/meet");
        fields.put("eventColor", "teal");
        return fields;
    }

    private static Map<String, Object> series(Map<String, Object> schedule, String frequency, String until,
                                               Map<String, Object> label) {
        schedule.put("requestId", key());
        var repeat = new HashMap<String, Object>();
        repeat.put("frequency", frequency);
        repeat.put("until", until);
        repeat.put("weekdays", frequency.equals("WEEKLY") ? List.of(1, 4) : List.of());
        if (label != null) repeat.put("occurrenceLabel", label);
        return Map.of("schedule", schedule, "repeat", repeat);
    }

    private List<Schedule> daily() throws Exception {
        call(post(SERIES), series(fields("2032-03-01"), "DAILY", "2032-03-03", SUBMIT), 201);
        var saved = rows();
        assertThat(saved).hasSize(3);
        return saved;
    }

    @ParameterizedTest
    @ValueSource(strings = {"DAILY", "WEEKLY", "MONTHLY"})
    void everySavedOccurrenceHasItsOwnLabelAndCompleteSchedule(String frequency) throws Exception {
        var dates = switch (frequency) {
            case "MONTHLY" -> List.of("2032-01-27", "2032-02-27", "2032-03-27");
            case "WEEKLY" -> List.of("2032-03-01", "2032-03-04", "2032-03-08");
            default -> List.of("2032-03-01", "2032-03-02", "2032-03-03");
        };
        boolean allDay = frequency.equals("MONTHLY");
        var original = fields(dates.get(0));
        if (allDay) original.putAll(Map.of("startTime", "00:00", "endTime", "23:59"));
        String otherMonth = dates.get(1).substring(0, 7);
        call(put("/api/day-labels/{date}", dates.get(1)), Map.of("labelId", -1, "previousLabelId", 0,
                "customName", "휴가", "customColor", "green"), 200);
        List<?> before = month(otherMonth).read("$.dayLabels");
        var body = series(original, frequency, dates.get(2), SUBMIT);
        var first = call(post(SERIES), body, 201);
        assertThat(first.<Map<String, Object>>read("$.occurrenceLabel")).isEqualTo(SUBMIT);
        assertThat(call(post(SERIES), body, 200).read("$.id", Long.class)).isEqualTo(first.read("$.id", Long.class));
        var saved = rows();
        assertThat(saved).extracting(s -> s.getScheduleDate().toString()).containsExactlyElementsOf(dates);
        for (var s : saved) {
            assertThat(s.getOccurrenceLabel()).isEqualTo(new Schedule.OccurrenceLabel(-1L, "서류 제출", "purple"));
            String date = s.getScheduleDate().toString();
            var expected = fields(date);
            if (allDay) expected.putAll(Map.of("startTime", "00:00", "endTime", "23:59"));
            List<Map<String, Object>> items = month(date.substring(0, 7)).read("$.schedules");
            assertThat(items).filteredOn(item -> date.equals(item.get("date"))).singleElement().satisfies(item -> {
                assertThat(item).containsAllEntriesOf(expected).containsEntry("occurrenceLabel", SUBMIT)
                        .containsEntry("recurring", true);
                assertThat(((Number) item.get("id")).longValue()).isEqualTo(s.getId());
            });
        }
        assertThat(month(otherMonth).<List<?>>read("$.dayLabels")).isEqualTo(before);
        if (allDay) assertThat(month("2032-03").<List<?>>read("$.dayLabels")).isEmpty();
    }

    @Test void omittedLabelUsesStartDayWithoutWritingOtherDayLabels() throws Exception {
        call(put("/api/day-labels/2032-03-01"), Map.of("labelId", -1, "previousLabelId", 0,
                "customName", "서류 제출", "customColor", "purple"), 200);
        List<?> before = month("2032-03").read("$.dayLabels");
        call(post(SERIES), series(fields("2032-03-01"), "DAILY", "2032-03-03", null), 201);
        var current = month("2032-03");
        assertThat(current.<List<Map<String, Object>>>read("$.schedules[*].occurrenceLabel"))
                .containsExactly(SUBMIT, SUBMIT, SUBMIT);
        assertThat(current.<List<?>>read("$.dayLabels")).isEqualTo(before);
    }

    @Test void regularLabelIsSnapshotOfOwnedNameAndColor() throws Exception {
        Map<String, Object> source = month("2032-03").read("$.labels[0]");
        Object id = source.get("id");
        var snapshot = Map.of("labelId", id, "customName", source.get("name"), "customColor", source.get("color"));
        call(post(SERIES), series(fields("2032-03-01"), "DAILY", "2032-03-03", Map.of("labelId", id)), 201);
        call(put("/api/labels/{id}", id).headers(settingsHeaders(mvc, session)),
                Map.of("previousName", source.get("name"), "previousColor", source.get("color"),
                "name", "변경한 라벨", "color", "orange"), 200);
        assertThat(month("2032-03").<List<Map<String, Object>>>read("$.schedules[*].occurrenceLabel"))
                .containsExactly(snapshot, snapshot, snapshot);
    }

    @Test void monthDistinguishesUnlabelledSeriesFromStandaloneSchedule() throws Exception {
        call(post(SERIES), series(fields("2032-03-01"), "DAILY", "2032-03-02", null), 201);
        call(post("/api/schedules"), fields("2032-03-05"), 201);
        List<Map<String, Object>> items = month("2032-03").read("$.schedules");
        assertThat(items).hasSize(3).allSatisfy(item -> {
            assertThat(item.get("occurrenceLabel")).isNull();
            assertThat(item).containsEntry("recurring", !"2032-03-05".equals(item.get("date")));
        });
    }

    private Map<String, Object> edit(Long id, String scope, Map<String, ?> changes) throws Exception {
        var view = call(get(REPEAT, id), null, 200);
        Map<String, Object> schedule = view.read("$.schedule");
        schedule.keySet().removeAll(Set.of("id", "recurring", "occurrenceLabel"));
        schedule.putAll(changes);
        return new HashMap<>(Map.of("requestId", key(), "version", view.read("$.version", String.class),
                "scope", scope, "schedule", schedule));
    }

    @ParameterizedTest
    @ValueSource(strings = {"THIS", "FOLLOWING", "ALL"})
    void zeroLabelClearsOnlyTheChosenOccurrences(String scope) throws Exception {
        Long middle = daily().get(1).getId();
        var command = edit(middle, scope, Map.of());
        command.put("occurrenceLabel", Map.of("labelId", 0));
        call(put(EDIT, middle), command, 200);
        assertThat(rows()).extracting(row -> row.getOccurrenceLabel() == null).containsExactly(
                scope.equals("ALL"), true, !scope.equals("THIS"));
    }

    private MockHttpSession teammate() throws Exception {
        var peer = TestAccounts.surveyed(mvc, key() + "@example.test", "팀원", "STUDENT", "SOLO");
        var team = call(post("/api/teams"), Map.of("name", "repeat-team"), 201);
        String code = team.read("$.team.inviteCode");
        mvc.perform(post("/api/teams/join").session(peer).header(TestAccounts.HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(Map.of("inviteCode", code))))
                .andExpect(status().isOk());
        return peer;
    }

    private void assertTeamMemos(MockHttpSession peer, String... expected) throws Exception {
        var response = mvc.perform(get("/api/teams/calendar").session(peer).param("month", "2032-03"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        List<Map<String, Object>> items = JsonPath.read(response, "$.members[*].schedules[*]");
        assertThat(items).hasSize(expected.length);
        for (int i = 0; i < expected.length; i++) {
            String date = LocalDate.of(2032, 3, i + 1).toString();
            String memo = expected[i];
            assertThat(items).filteredOn(item -> date.equals(item.get("date"))).singleElement().satisfies(item -> {
                assertThat(item.get("memo")).isEqualTo(memo);
                assertThat(item).containsEntry("memoShared", memo != null);
            });
        }
    }

    private List<Schedule> visibleSeries() throws Exception {
        var original = fields("2032-03-01");
        original.put("privateToMe", false);
        call(post(SERIES), series(original, "DAILY", "2032-03-03", null), 201);
        return rows();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ALL", "FOLLOWING"})
    void privateReplacementNeverInheritsAnotherOccurrencesSharing(String scope) throws Exception {
        var peer = teammate();
        var saved = visibleSeries();
        Long middle = saved.get(1).getId();
        for (int i : List.of(0, 2)) {
            Long id = saved.get(i).getId();
            call(put(EDIT, id), edit(id, "THIS", Map.of("memoShared", true)), 200);
        }
        assertTeamMemos(peer, "원본 메모", null, "원본 메모");
        call(put(EDIT, middle), edit(middle, scope, Map.of("memo", "비공유 예시", "memoShared", false)), 200);
        boolean following = scope.equals("FOLLOWING");
        assertThat(rows()).extracting(Schedule::getMemo)
                .containsExactly(following ? "원본 메모" : "비공유 예시", "비공유 예시", "비공유 예시");
        assertThat(rows()).extracting(Schedule::isMemoShared).containsExactly(following, false, false);
        assertTeamMemos(peer, following ? "원본 메모" : null, null, null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ALL", "FOLLOWING"})
    void sharingOnlyOpensSelectedMemoAndUnrelatedChangesPreserveExceptions(String scope) throws Exception {
        var peer = teammate();
        var saved = visibleSeries();
        Long middle = saved.get(1).getId();
        Long last = saved.get(2).getId();
        call(put(EDIT, last), edit(last, "THIS", Map.of("memo", "민감한 메모")), 200);
        call(put(EDIT, middle), edit(middle, scope, Map.of("memoShared", true)), 200);
        assertTeamMemos(peer, null, "원본 메모", null);
        call(put(EDIT, middle), edit(middle, scope, Map.of("title", "제목 변경")), 200);
        assertThat(rows()).extracting(Schedule::getMemo).containsExactly("원본 메모", "원본 메모", "민감한 메모");
        assertTeamMemos(peer, null, "원본 메모", null);
        call(put(EDIT, middle), edit(middle, scope, Map.of("memo", "공유용", "memoShared", true)), 200);
        assertTeamMemos(peer, scope.equals("ALL") ? "공유용" : null, "공유용", "공유용");
        call(put(EDIT, middle), edit(middle, scope, Map.of("memoShared", false)), 200);
        assertTeamMemos(peer, null, null, null);
    }

    @Test void omittedSharingIsPrivateOnMemoReplacementAndEmptyMemoClearsSharing() throws Exception {
        var saved = visibleSeries();
        Long first = saved.get(0).getId();
        call(put(EDIT, first), edit(first, "ALL", Map.of("memo", "공개", "memoShared", true)), 200);
        var changes = new HashMap<String, Object>();
        changes.put("memo", "비공개");
        changes.put("memoShared", null);
        call(put(EDIT, first), edit(first, "ALL", changes), 200);
        assertThat(rows()).allSatisfy(row -> {
            assertThat(row.getMemo()).isEqualTo("비공개");
            assertThat(row.isMemoShared()).isFalse();
        });
        call(put(EDIT, first), edit(first, "ALL", Map.of("memo", "", "memoShared", true)), 200);
        assertThat(rows()).allSatisfy(row -> {
            assertThat(row.getMemo()).isNull();
            assertThat(row.isMemoShared()).isFalse();
        });
    }

    @Test void thisMovesOnlyOneSlotAndAllPreservesUnchangedExceptions() throws Exception {
        var saved = daily();
        Long middle = saved.get(1).getId();
        var change = edit(middle, "THIS", Map.of("date", "2032-03-10", "endDate", "2032-03-12",
                "startTime", "00:00", "endTime", "23:59", "memo", "예외", "address", "부산", "eventColor", "orange"));
        change.put("occurrenceLabel", REVIEW);
        var result = call(put(EDIT, middle), change, 200);
        assertThat(result.read("$.id", Long.class)).isEqualTo(middle);
        assertThat(result.<Map<String, Object>>read("$.occurrenceLabel")).isEqualTo(REVIEW);
        assertThat(rows()).extracting(Schedule::getMemo).containsExactly("원본 메모", "원본 메모", "예외");
        Long last = saved.get(2).getId();
        call(put(EDIT, last), edit(last, "FOLLOWING", Map.of("title", "마지막")), 200);
        assertThat(rows()).extracting(Schedule::getTitle).containsExactly("마감 일정", "마지막", "마감 일정");
        Long first = saved.get(0).getId();
        call(put(EDIT, first), edit(first, "ALL", Map.of("title", "일괄 변경")), 200);
        List<Map<String, Object>> items = month("2032-03").read("$.schedules");
        assertThat(items).hasSize(3).allSatisfy(item -> {
            assertThat(item).containsEntry("title", "일괄 변경");
            if (((Number) item.get("id")).longValue() == middle) {
                assertThat(item).containsEntry("occurrenceLabel", REVIEW).containsEntry("memo", "예외")
                        .containsEntry("address", "부산").containsEntry("eventColor", "orange")
                        .containsEntry("date", "2032-03-10").containsEntry("endDate", "2032-03-12")
                        .containsEntry("startTime", "00:00").containsEntry("endTime", "23:59");
            } else {
                assertThat(item).containsEntry("occurrenceLabel", SUBMIT).containsEntry("memo", "원본 메모");
            }
        });
    }

    @Test void followingCopiesChangesOnceAndRejectsDifferentLabelUnderSameKey() throws Exception {
        var saved = daily();
        Long id = saved.get(1).getId();
        var changes = Map.of("title", "수정", "startTime", "00:00", "endTime", "23:59", "remindMinutes", 30,
                "privateToMe", false, "memo", "공유 메모", "memoShared", true, "address", "인천",
                "meetingUrl", "https://example.test/new", "eventColor", "blue");
        var command = edit(id, "FOLLOWING", changes);
        command.put("occurrenceLabel", REVIEW);
        var result = call(put(EDIT, id), command, 200);
        assertThat(result.read("$.id", Long.class)).isEqualTo(id);
        assertThat(result.read("$.title", String.class)).isEqualTo("수정");
        var replay = call(put(EDIT, id), command, 200);
        assertThat(replay.read("$.revision", Long.class)).isEqualTo(result.read("$.revision", Long.class));
        command.put("occurrenceLabel", SUBMIT);
        call(put(EDIT, id), command, 409);
        List<Map<String, Object>> items = month("2032-03").read("$.schedules");
        assertThat(items).hasSize(3);
        for (int i = 0; i < saved.size(); i++) {
            var row = saved.get(i);
            var expected = fields(row.getScheduleDate().toString());
            if (i > 0) expected.putAll(changes);
            assertThat(items.get(i)).containsAllEntriesOf(expected).containsEntry("occurrenceLabel", i == 0 ? SUBMIT : REVIEW);
            assertThat(((Number) items.get(i).get("revision")).longValue()).isEqualTo(row.getRevision() + (i == 0 ? 0 : 1));
        }
    }

    @Test void wrongOwnerForeignLabelStaleMemberAndStaleRevisionCannotOverwrite() throws Exception {
        var saved = daily();
        Long id = saved.get(0).getId();
        var stale = edit(id, "ALL", Map.of("title", "덮어쓰기"));
        var other = TestAccounts.surveyed(mvc, key() + "@example.test", "다른회원", "STUDENT", "SOLO");
        mvc.perform(put(EDIT, id).session(other).header(TestAccounts.HEADER, "fetch")
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(stale))).andExpect(status().isNotFound());
        String calendar = mvc.perform(get("/api/calendar").param("month", "2032-03").session(other))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Number foreign = JsonPath.read(calendar, "$.labels[0].id");
        call(post(SERIES), series(fields("2032-04-01"), "DAILY", "2032-04-03", Map.of("labelId", foreign)), 400);
        assertThat(rows()).hasSize(3);
        var invalid = edit(id, "ALL", Map.of("title", "거부"));
        invalid.put("occurrenceLabel", Map.of("labelId", foreign));
        call(put(EDIT, id), invalid, 400);
        Long last = saved.get(2).getId();
        call(put(EDIT, last), edit(last, "THIS", Map.of("memo", "새 메모")), 200);
        call(put(EDIT, id), stale, 409);
        call(put(EDIT, last), edit(last, "ALL", Map.of("revision", saved.get(2).getRevision(), "title", "거부")), 409);
        assertThat(rows()).extracting(Schedule::getTitle).containsOnly("마감 일정");
        assertThat(rows()).extracting(Schedule::getMemo).containsExactly("원본 메모", "원본 메모", "새 메모");
    }

    @Test void lateFailureRollsBackScheduleLabelRevisionAndRequestReceipt() throws Exception {
        var original = fields("2999-12-29");
        original.putAll(Map.of("endDate", "2999-12-29", "startTime", "08:00", "endTime", "09:00"));
        var body = series(original, "DAILY", "2999-12-31", SUBMIT);
        Long id = call(post(SERIES), body, 201).read("$.id", Long.class);
        call(post(SERIES), Map.of("schedule", original, "repeat", Map.of("frequency", "DAILY", "until", "2999-12-31",
                "weekdays", List.of(), "occurrenceLabel", REVIEW)), 409);
        List<?> before = month("2999-12").read("$.schedules");
        assertThat(before).hasSize(3);
        var invalid = edit(id, "ALL", Map.of("title", "변경", "endDate", "2999-12-30"));
        invalid.put("occurrenceLabel", REVIEW);
        call(put(EDIT, id), invalid, 400);
        assertThat(month("2999-12").<List<?>>read("$.schedules")).isEqualTo(before);
        invalid.put("scope", "THIS");
        call(put(EDIT, id), invalid, 200);
        assertThat(month("2999-12").<List<String>>read("$.schedules[*].title")).containsExactly("변경", "마감 일정", "마감 일정");
    }

    @ParameterizedTest
    @ValueSource(strings = {"THIS", "FOLLOWING", "ALL"})
    void legacyDeleteAndTrashRestoreRetainSeriesMembershipAndSnapshot(String scope) throws Exception {
        var saved = daily();
        Long pivot = saved.get(1).getId();
        var targets = switch (scope) {
            case "THIS" -> List.of(pivot);
            case "FOLLOWING" -> List.of(pivot, saved.get(2).getId());
            default -> saved.stream().map(Schedule::getId).toList();
        };
        var command = Map.of("requestId", key(), "scope", scope, "action", "DELETE",
                "version", call(get(REPEAT, pivot), null, 200).read("$.version", String.class));
        for (int i = 0; i < 2; i++) {
            assertThat(call(put(REPEAT, pivot), command, 200).read("$.affected", Integer.class)).isEqualTo(targets.size());
        }
        assertThat(rows()).extracting(Schedule::getId).containsExactlyElementsOf(saved.stream()
                .map(Schedule::getId).filter(id -> !targets.contains(id)).toList());
        List<Map<String, Number>> trash = call(get("/api/calendar/trash"), null, 200).read("$.items");
        assertThat(trash).extracting(item -> item.get("id").longValue()).containsExactlyInAnyOrderElementsOf(targets);
        for (var item : trash) {
            call(post("/api/calendar/trash/{id}/restore", item.get("id"))
                    .param("revision", item.get("revision").toString()), null, 204);
        }
        assertThat(rows()).extracting(Schedule::getId).containsExactlyElementsOf(saved.stream().map(Schedule::getId).toList());
        assertThat(call(get(REPEAT, pivot), null, 200).read("$.count", Integer.class)).isEqualTo(3);
        assertThat(month("2032-03").<List<Map<String, Object>>>read("$.schedules")).hasSize(3)
                .allSatisfy(item -> assertThat(item).containsEntry("occurrenceLabel", SUBMIT).containsEntry("recurring", true));
    }

    @Test void explicitTimedSeriesKeepsItsKindAndRejectsChangedRetry() throws Exception {
        var form = fields("2032-03-01");
        form.putAll(Map.of("startTime", "00:00", "endTime", "23:59", "allDay", false));
        var body = series(form, "DAILY", "2032-03-03", SUBMIT);
        call(post(SERIES), body, 201);
        form.put("allDay", true);
        call(post(SERIES), body, 409);
        Long first = rows().get(0).getId();
        call(put(EDIT, first), edit(first, "ALL", Map.of("title", "제목 수정")), 200);
        assertThat(month("2032-03").<List<Boolean>>read("$.schedules[*].allDay")).containsExactly(false, false, false);
        call(put(EDIT, first), edit(first, "ALL", Map.of("allDay", true)), 200);
        assertThat(month("2032-03").<List<Boolean>>read("$.schedules[*].allDay")).containsExactly(true, true, true);
    }
}
