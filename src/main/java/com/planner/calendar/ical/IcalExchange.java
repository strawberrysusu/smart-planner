package com.planner.calendar.ical;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.CalendarService;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.calendar.DateTexts;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.common.Letters;
import com.planner.user.UserRepository;

@Service
public class IcalExchange {
    static final int MAX_EVENTS = 100;
    private static final String DOMAIN = "@smartplanner.invalid";
    private static final Pattern NATIVE = Pattern.compile("s-([1-9][0-9]{0,18})-[A-Za-z0-9_-]{43}@smartplanner\\.invalid");
    private static final Pattern IMPORTED = Pattern.compile("ical-[0-9a-f]{56}");
    private final ScheduleRepository schedules;
    private final CalendarService calendar;
    private final UserRepository users;
    private final Clock clock;

    public IcalExchange(ScheduleRepository schedules, CalendarService calendar, UserRepository users, Clock clock) {
        this.schedules = schedules; this.calendar = calendar; this.users = users; this.clock = clock;
    }

    // 팀 정보·메모·참석자·주소가 파일에 섞이지 않도록 내보낼 필드를 제한한다.
    public record Row(String uid, String title, String date, String endDate, String startTime, String endTime, Boolean allDay) {}
    public record ImportRow(String uid, String title, String date, String endDate, String startTime, String endTime,
            Boolean allDay, String memo, String address, String meetingUrl, String eventColor, Integer remindMinutes) {}
    // skipped에는 trashed도 포함된다.
    public record Counts(int created, int skipped, int trashed) {}

    @Transactional(readOnly = true)
    public List<Row> exportRows(long user, Long selected) {
        List<Schedule> rows = selected == null
                ? schedules.findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(user,
                        LocalDate.of(1900, 1, 1), LocalDate.of(2999, 12, 31))
                : List.of(schedules.findByIdAndUserId(selected, user).orElseThrow(() ->
                        new CalendarRuleException(HttpStatus.NOT_FOUND, "내 일정을 찾을 수 없습니다.")));
        return rows.stream().map(s -> new Row(uid(s), s.getTitle(), s.getScheduleDate().toString(),
                s.getEndDate() == null ? null : s.getEndDate().toString(), DateTexts.formatTime(s.getStartTime()),
                DateTexts.formatTime(s.getEndTime()), s.isAllDay())).toList();
    }

    private static byte[] hash(String text) {
        try { return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static String uid(Schedule s) {
        String key = s.getRequestId();
        if (key != null && IMPORTED.matcher(key).matches()) return key + DOMAIN;
        String fingerprint = Base64.getUrlEncoder().withoutPadding().encodeToString(hash(s.getId() + ":" + s.getUserId() + ":" + key));
        return "s-" + s.getId() + "-" + fingerprint + DOMAIN;
    }

    private static String key(String uid) {
        if (uid.endsWith(DOMAIN)) {
            String token = uid.substring(0, uid.length() - DOMAIN.length());
            if (IMPORTED.matcher(token).matches()) return token;
        }
        return "ical-" + java.util.HexFormat.of().formatHex(hash(uid), 0, 28);
    }

    private static void bad(String why) { throw new CalendarRuleException(HttpStatus.BAD_REQUEST, why); }

    private Integer futureReminder(ImportRow row, LocalDate date, LocalTime start) {
        Integer minutes = row.remindMinutes();
        if (minutes == null) return null;
        if (!Schedule.REMIND_CHOICES.contains(minutes)) bad("알림 시각을 다시 골라 주세요.");
        LocalTime effectiveStart = Boolean.TRUE.equals(row.allDay()) ? LocalTime.MIDNIGHT : start;
        return Schedule.remindAtOf(date, effectiveStart, minutes).isAfter(LocalDateTime.now(clock)) ? minutes : null;
    }

    @Transactional
    public Counts importRows(long user, ImportRow[] rows) {
        if (rows == null || rows.length == 0 || rows.length > MAX_EVENTS) bad("파일 하나는 1~100건이어야 합니다.");
        users.findByIdForUpdate(user).orElseThrow();
        var seen = new HashMap<String, ImportRow>();
        int created = 0, trashed = 0;
        for (ImportRow r : rows) {
            if (r == null || r.uid() == null || r.uid().isBlank() || r.uid().getBytes(StandardCharsets.UTF_8).length > 255
                    || r.uid().codePoints().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) bad("잘못된 UID입니다.");
            if (r.title() == null || !Letters.hasVisible(r.title()) || Letters.count(r.title()) > 50
                    || !Letters.clean(r.title()).equals(r.title()) || r.title().codePoints().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\t')) bad("제목은 앞뒤 공백·숨은 서식 문자 없는 1~50자여야 합니다.");
            LocalDate start = DateTexts.parseDate(r.date()), last = DateTexts.parseDate(r.endDate());
            LocalTime a = DateTexts.parseTime(r.startTime()), b = DateTexts.parseTime(r.endTime());
            if (start == null || last == null || a == null || (b == null && r.endTime() != null)) bad("잘못된 날짜 또는 시각입니다.");
            ImportRow previous = seen.putIfAbsent(r.uid(), r);
            if (previous != null) {
                if (!previous.equals(r)) bad("한 파일에 내용이 다른 동일 UID 일정이 있습니다.");
                continue;
            }
            var nativeId = NATIVE.matcher(r.uid());
            if (nativeId.matches()) {
                try {
                    if (schedules.findByIdAndUserId(Long.parseLong(nativeId.group(1)), user)
                            .filter(s -> uid(s).equals(r.uid())).isPresent()) continue;
                } catch (NumberFormatException ignored) { /* long 범위를 넘는 번호는 외부 UID로 처리한다. */ }
            }
            String requestKey = key(r.uid());
            // 가져오기로 휴지통의 일정을 복원하거나 나머지 일정까지 취소하지 않는다.
            if (schedules.countTrashedRequest(user, requestKey) > 0) { trashed++; continue; }
            var details = new Schedule.Details(r.memo(), false, r.address(), r.meetingUrl(), r.eventColor());
            var input = new ScheduleInput(start, last, a, b, r.title(), futureReminder(r, start, a),
                    true, details, null, r.allDay());
            var result = calendar.createSchedule(user, input, requestKey);
            if (result.created()) created++;
        }
        return new Counts(created, rows.length - created, trashed);
    }
}
