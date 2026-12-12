// ====================================================================================
// 이 파일 한눈에 보기: IcalExchange.java
// ====================================================================================
// [한마디로]
// 일정을 "파일"로 내보내고(내보내기), 다른 곳에서 만든 일정 파일의 내용을 받아 들이는(가져오기)
// 서비스예요. 서비스(Service)는 식당의 주방 같은 곳이에요. 컨트롤러(주문 받는 직원)가 넘겨 준
// 주문을 규칙대로 처리해요. 이 주방은 "일정 목록을 담아 가는 도시락(파일)"을 싸고 푸는 일을 맡아요.
//
// [왜 필요한가요]
// 이 파일이 없으면 다른 달력 앱(구글 캘린더 등)과 일정을 주고받을 수 없어요.
// 가져오기에는 위험도 있어요. 남이 만든 파일에는 이상한 글자나 엄청난 양이 들어 있을 수 있고,
// 같은 파일을 두 번 넣으면 일정이 두 배가 될 수 있어요. 그래서 여기서 하나하나 검사하고,
// 일정마다 "고유 이름(UID)"을 붙여서 같은 일정이 두 번 들어오지 않게 막아요.
//
// [사이트에서 언제 실행되나요]
// 화면 위쪽의 "일정 도구" 버튼을 누르고 "일정 파일" 탭에서 아래를 누를 때 실행돼요.
// (frontend/src/review/IcsPanel.tsx 에서 확인했어요.)
// - "내 일정 전체 .ics" 또는 "선택한 내 일정 .ics" 를 누르면 exportRows 가 돌아요.
// - 파일을 고른 뒤 "내 캘린더로 가져오기" 를 누르면 importRows 가 돌아요.
//
// [앞뒤로 이어지는 파일]
// 브라우저 → IcalController.java → 이 파일
// 이 파일 → ScheduleRepository(일정 읽기), CalendarService 의 createSchedule(일정 만들기),
//          UserRepository(회원 줄 잠그기), DateTexts·Letters(날짜와 글자 검사)
//
// [이 파일에 나오는 낯선 말]
// - .ics 파일: 달력 앱들이 일정을 주고받을 때 쓰는 파일 모양이에요. 이 파일의 글자 → 표 변환은
//   화면(frontend/src/review/ics.ts)이 하고, 서버는 변환된 목록(Row)만 받아요.
// - UID: 일정마다 붙는 고유 이름이에요. 같은 UID 면 같은 일정으로 봐요.
// - 서비스(@Service): "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부
//   없던 일이 돼요.
// - 해시(hash): 원래 값으로 되돌릴 수 없게 바꾼 값이에요. 여기서는 UID 의 일부를 만드는 데 써요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 calendar 폴더 아래의 ical 폴더(패키지)에 있어요.
// ical 은 일정 파일(.ics)을 주고받는 일을 모아 둔 곳이에요.
package com.planner.calendar.ical;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - MessageDigest: 글자를 해시(SHA-256)로 바꿔 주는 자바 기본 도구
// - Base64: 바이트 덩어리를 영문·숫자 글자로 바꿔 주는 자바 기본 도구
// - Pattern: "이런 모양의 글자인가"를 따지는 규칙표(정규식)를 만드는 자바 기본 도구
// - CalendarRuleException: 일정 규칙을 어겼을 때 던지는 예외. 응답 번호와 안내 문장을 담아요
// - Letters: 글자 수 세기와 숨은 글자 걸러내기 도구 / DateTexts: 날짜·시각 글자를 읽는 도구
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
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

// 일정 파일 내보내기와 가져오기를 맡은 주방이에요.
//
// @Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요. 스프링이 켜질 때
// 이 클래스의 객체를 하나 만들어 두고, 컨트롤러(IcalController)가 쓸 수 있게 넣어 줘요.
@Service
public class IcalExchange {
    // 한 번에 가져올 수 있는 일정의 최대 개수예요. 내보내기에는 이 제한을 적용하지 않아요. 너무 많이 한꺼번에 넣어서 서버가 느려지는 걸
    // 막으려는 한도예요. (static final = 모두가 같이 쓰고, 바꿀 수 없는 값)
    static final int MAX_EVENTS = 100;
    // 우리 서버가 만든 UID 의 뒤에 붙이는 꼬리예요. ".invalid" 는 "진짜 인터넷 주소가 아니다"라는
    // 뜻의 약속된 이름이라서, 이 UID 가 어디로도 연결되지 않는 이름표일 뿐임을 보여 줘요.
    private static final String DOMAIN = "@smartplanner.invalid";
    // 우리 서버가 내보낼 때 만든 UID 의 모양이에요.
    // 예: s-12-(영문·숫자·밑줄·붙임표 조합 43글자)@smartplanner.invalid. 가운데 12 는 일정 번호예요.
    private static final Pattern NATIVE = Pattern.compile("s-([1-9][0-9]{0,18})-[A-Za-z0-9_-]{43}@smartplanner\\.invalid");
    // 다른 곳에서 가져온 일정의 "요청 번호" 모양이에요. ical- 뒤에 영문·숫자 56글자가 와요.
    private static final Pattern IMPORTED = Pattern.compile("ical-[0-9a-f]{56}");
    // 일정을 DB 에서 읽는 창고 담당이에요.
    private final ScheduleRepository schedules;
    // 일정을 실제로 만드는 주방(CalendarService)이에요. 가져온 일정도 같은 규칙으로 만들려고 써요.
    private final CalendarService calendar;
    // 회원을 DB 에서 찾는 창고 담당이에요. 가져오는 동안 그 회원의 줄을 잠그는 데 써요.
    private final UserRepository users;

    // 생성자예요. 스프링이 위의 세 도구를 찾아서 넣어 줘요(주입). 받은 것을 위 칸들에 담아 둬요.
    public IcalExchange(ScheduleRepository schedules, CalendarService calendar, UserRepository users) {
        this.schedules = schedules; this.calendar = calendar; this.users = users;
    }

    // Row: 일정 하나를 파일로 주고받을 때의 양식이에요. 칸은 UID, 제목, 시작 날짜, 끝 날짜,
    // 시작 시각, 끝 시각이에요. 날짜와 시각은 "2026-12-12", "09:30" 같은 글자예요.
    // 일부러 이 여섯 칸만 적어 둬서(허용 목록), 일정 카드 전체나 팀 정보, 메모, 참석자, 주소가
    // 실수로 파일에 딸려 나가지 않아요.
    public record Row(String uid, String title, String date, String endDate, String startTime, String endTime) {}
    // Counts: 가져오기 결과예요. created = 새로 만든 일정 수, skipped = 건너뛴(이미 있던) 일정 수.
    public record Counts(int created, int skipped) {}

    // ------------------------------------------------------------------------------
    // exportRows: 내 일정을 파일용 목록으로 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 일정을 Row 목록으로 바꿔서 돌려줘요. 전체를 내보내거나, 하나만 골라 내보내요.
    // [언제 불리나요] "내 일정 전체 .ics" 또는 "선택한 내 일정 .ics" 를 눌렀을 때 IcalController 가 불러요.
    // [받는 것] user = 로그인한 회원 번호, selected = 고른 일정 번호 (null 이면 전체)
    // [돌려주는 것] Row 목록. 일정이 없는 번호를 골랐거나 남의 일정이면 404(그런 것이 없어요)예요.
    //
    // @Transactional(readOnly = true): DB 를 읽기만 하는 묶음이라는 표시예요. 고치는 일이 없다고
    // 알려 주면 DB 가 더 가볍게 일해요.
    @Transactional(readOnly = true)
    public List<Row> exportRows(long user, Long selected) {
        // 1단계. 어떤 일정을 내보낼지 정해요.
        // (문법) 조건 ? 값1 : 값2 는 "조건이 맞으면 값1, 아니면 값2"예요.
        // - 고른 번호가 없으면(null): 내 일정을 시작 날짜, 시작 시각 순서로 전부 꺼내요.
        //   1900년 1월 1일부터 2999년 12월 31일까지라서 사실상 "모두"예요.
        // - 번호가 있으면: 그 번호이면서 내 것인 일정만 찾고, 없으면 404 로 알려요.
        //   (남의 일정 번호를 넣어 봐도 "없다"로 답해서, 그 번호가 있는지조차 알 수 없어요.)
        // 휴지통에 있는 일정은 Schedule 의 설정 때문에 처음부터 꺼내지지 않아요.
        List<Schedule> rows = selected == null
                ? schedules.findByUserIdAndScheduleDateBetweenOrderByScheduleDateAscStartTimeAsc(user,
                        LocalDate.of(1900, 1, 1), LocalDate.of(2999, 12, 31))
                : List.of(schedules.findByIdAndUserId(selected, user).orElseThrow(() ->
                        new CalendarRuleException(HttpStatus.NOT_FOUND, "내 일정을 찾을 수 없습니다.")));
        // 2단계. 일정 카드(Schedule)를 하나씩 Row 양식으로 옮겨 적어요.
        // (문법) .stream().map(s -> ...) 는 목록을 하나씩 흘려보내면서 s 를 새 모양으로 바꾸고,
        // .toList() 가 바뀐 것들을 다시 목록으로 모아요.
        // 끝 날짜가 없으면 null, 시각은 "HH:mm" 글자로(없으면 null) 바꿔요.
        return rows.stream().map(s -> new Row(uid(s), s.getTitle(), s.getScheduleDate().toString(),
                s.getEndDate() == null ? null : s.getEndDate().toString(), DateTexts.formatTime(s.getStartTime()),
                DateTexts.formatTime(s.getEndTime()))).toList();
    }

    // hash: 글자를 SHA-256 해시(되돌릴 수 없는 32바이트 값)로 바꿔요. UID 를 만들 때만 써요.
    // SHA-256 이 없는 자바는 없어서 NoSuchAlgorithmException 은 사실상 일어나지 않지만, 자바가
    // 처리하라고 요구하니 일어나면 서버 고장(IllegalStateException)으로 바꿔 던져요.
    private static byte[] hash(String text) {
        try { return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    // uid: 일정 하나의 고유 이름(UID)을 만들어요. 내보낼 때 파일에 적히는 이름이에요.
    // 두 가지 경우가 있어요.
    // - 다른 곳에서 가져온 일정이면: 가져올 때 저장해 둔 요청 번호(ical-...)에 꼬리를 붙여서 써요.
    //   처음 외부에서 받은 UID 와는 다를 수 있어요. 플래너에서 다시 내보낼 때마다 같은 값을 써요.
    // - 우리가 만든 일정이면: "s-일정번호-지문@smartplanner.invalid" 모양이에요.
    //   지문은 일정 번호, 회원 번호, 요청 번호를 해시한 값이에요. 일정 번호는 UID 앞에 그대로 보이고
    //   회원 번호와 요청 번호는 따로 적지 않아요. 해시는 Base64 방식으로 글자로 바꿔요.
    private static String uid(Schedule s) {
        // 일정에 저장된 요청 번호예요. 일정을 만들 때 붙었고, 없을 수도 있어요(null).
        String key = s.getRequestId();
        // 가져온 일정의 모양(ical-...)이면 그것을 UID 로 써요.
        if (key != null && IMPORTED.matcher(key).matches()) return key + DOMAIN;
        // 아니면 해시로 지문을 만들어 UID 를 지어요. withoutPadding 은 끝의 = 를 떼는 설정이에요.
        String fingerprint = Base64.getUrlEncoder().withoutPadding().encodeToString(hash(s.getId() + ":" + s.getUserId() + ":" + key));
        return "s-" + s.getId() + "-" + fingerprint + DOMAIN;
    }

    // key: 가져온 UID 를 우리 DB 의 "요청 번호"로 바꿔요. uid 메서드의 반대 방향이에요.
    // - 이미 우리 서버를 거친 가져온 일정의 UID 면 꼬리를 떼고 ical-... 를 그대로 돌려줘요.
    // - 그 밖의 UID(다른 달력 앱이 만든 것)는 해시의 앞 28바이트를 16진수로 적어
    //   "ical-" 뒤에 붙여요. 56글자가 돼서 위의 IMPORTED 모양과 맞아요.
    // 같은 UID 는 늘 같은 요청 번호가 되니까, 같은 파일을 두 번 넣어도 두 번째는 "이미 있음"으로
    // 처리돼요. (CalendarService 의 createSchedule 이 같은 요청 번호를 알아봐요.)
    private static String key(String uid) {
        if (uid.endsWith(DOMAIN)) {
            String token = uid.substring(0, uid.length() - DOMAIN.length());
            if (IMPORTED.matcher(token).matches()) return token;
        }
        return "ical-" + java.util.HexFormat.of().formatHex(hash(uid), 0, 28);
    }

    // bad: 400(보낸 내용이 잘못됐어요) 예외를 던져요. 아래 검사들이 같은 모양을 되풀이해서 줄여 뒀어요.
    // 던져진 예외는 IcalController 의 error 메서드가 받아서 응답으로 바꿔요.
    private static void bad(String why) { throw new CalendarRuleException(HttpStatus.BAD_REQUEST, why); }

    // ------------------------------------------------------------------------------
    // importRows: 일정 파일의 내용을 내 캘린더에 넣기
    // ------------------------------------------------------------------------------
    // [하는 일] 받은 Row 목록을 하나씩 검사하고, 새 일정이면 "나만 보기" 일정으로 저장해요.
    //   이미 있는 일정은 고치지 않고 건너뛰어요.
    // [언제 불리나요] "내 캘린더로 가져오기" 를 눌렀을 때 IcalController 가 불러요.
    // [받는 것] user = 로그인한 회원 번호, rows = 파일에서 읽어 낸 일정들
    // [돌려주는 것] Counts(새로 만든 수, 건너뛴 수). 검사에 걸리면 400 이고 아무것도 저장되지 않아요.
    // [예로 따라가 보기]
    //   일정 3건이 든 파일을 처음 가져온다면
    //   1) 3건이 1~100건 안이라 통과하고, 회원 줄을 잠가요.
    //   2) 일정마다 UID, 제목, 날짜를 검사하고 createSchedule 로 저장해요.
    //   3) Counts(3, 0) 이 돌아가요. 같은 파일을 또 가져오면 Counts(0, 3) 이 돌아가요.
    //
    // @Transactional: 한 묶음이라는 표시예요. 검사에 걸려 예외가 나면 그 전에 저장한 일정도
    // 모두 없던 일이 돼요. 그래서 "반만 들어가는" 일이 없어요.
    @Transactional
    public Counts importRows(long user, Row[] rows) {
        // 1단계. 일정이 한 건도 없거나 100건을 넘으면 거절해요. (rows == null 은 목록 자체가 없는 경우예요)
        if (rows == null || rows.length == 0 || rows.length > MAX_EVENTS) bad("파일 하나는 1~100건이어야 합니다.");
        // 2단계. 이 회원의 줄을 먼저 잠가요. 같은 회원이 가져오기를 동시에 두 번 눌러도
        // 한 줄로 서서 차례로 처리되고, 다시 시도해도 이미 저장된 일정을 덮어쓰지 않아요.
        // (orElseThrow 는 처리 시점에 회원을 찾지 못하면 예외를 던져 여기서 멈추라는 뜻이에요.)
        users.findByIdForUpdate(user).orElseThrow();
        // 이 파일 안에서 이미 본 UID 를 기억하는 표예요. (UID → 그때의 Row)
        var seen = new HashMap<String, Row>();
        // 새로 만든 일정을 세는 숫자예요.
        int created = 0;
        // 3단계. 일정을 하나씩 처리해요. (문법) for (Row r : rows) 는 "rows 의 칸을 하나씩 r 이라 부르며 반복"이에요.
        for (Row r : rows) {
            // 3-1. UID 검사. 비었거나, 255바이트를 넘거나, 빈칸·제어 문자(눈에 안 보이는 조작 글자)가
            // 들어 있으면 거절해요. (문법) || 는 "또는"이에요. 하나라도 맞으면 전체가 맞아요.
            if (r == null || r.uid() == null || r.uid().isBlank() || r.uid().getBytes(StandardCharsets.UTF_8).length > 255
                    || r.uid().codePoints().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) bad("잘못된 UID입니다.");
            // 3-2. 제목 검사. 비었거나, 화면에 보이는 글자가 없거나, 50자를 넘거나, 앞뒤 빈칸·숨은 서식
            // 글자가 있거나(clean 으로 다듬은 것과 다르면 그런 것이 있다는 뜻), 줄바꿈·탭 말고
            // 제어 문자가 있으면 거절해요. 일정 제목은 화면에서 쓰는 규칙(Letters)과 같게 맞춰요.
            if (r.title() == null || !Letters.hasVisible(r.title()) || Letters.count(r.title()) > 50
                    || !Letters.clean(r.title()).equals(r.title()) || r.title().codePoints().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\t')) bad("제목은 앞뒤 공백·숨은 서식 문자 없는 1~50자여야 합니다.");
            // 3-3. 날짜·시각 글자를 날짜와 시각 값으로 바꿔요. 읽을 수 없으면 null 이 나와요.
            // start = 시작 날짜, last = 끝 날짜, a = 시작 시각, b = 끝 시각
            LocalDate start = DateTexts.parseDate(r.date()), last = DateTexts.parseDate(r.endDate());
            LocalTime a = DateTexts.parseTime(r.startTime()), b = DateTexts.parseTime(r.endTime());
            // 시작 날짜, 끝 날짜, 시작 시각은 꼭 있어야 해요. 끝 시각은 없어도 되지만,
            // 글자가 적혀 있는데 읽을 수 없는 값이면(b 가 null 인데 글자는 있음) 거절해요.
            if (start == null || last == null || a == null || (b == null && r.endTime() != null)) bad("잘못된 날짜 또는 시각입니다.");
            // 3-4. 같은 파일 안에서 UID 가 겹치는지 봐요. putIfAbsent 는 "없으면 넣고, 이미 있으면
            // 있던 것을 돌려주기"예요. 있던 것(previous)이 있으면 겹친 거예요.
            Row previous = seen.putIfAbsent(r.uid(), r);
            if (previous != null) {
                // 내용이 다르면 어느 쪽이 맞는지 알 수 없으니 파일 전체를 거절해요.
                if (!previous.equals(r)) bad("한 파일에 내용이 다른 동일 UID 일정이 있습니다.");
                // 내용이 같으면 그냥 건너뛰어요. (continue = 이번 일정은 끝내고 다음 일정으로)
                continue;
            }
            // 3-5. 우리 서버가 내보낸 UID 인지 봐요. 맞으면 UID 안의 일정 번호를 꺼내서,
            // 내 일정 중 그 번호이면서 UID 도 똑같은 일정이 있는지 찾아요. 있으면 내가 내보냈다가
            // 다시 가져오는 것이니 건너뛰어요.
            var nativeId = NATIVE.matcher(r.uid());
            if (nativeId.matches()) {
                try {
                    if (schedules.findByIdAndUserId(Long.parseLong(nativeId.group(1)), user)
                            .filter(s -> uid(s).equals(r.uid())).isPresent()) continue;
                // 아래 /* */ 는 원래 있던 영어 주석이에요. "여기서 발급한 번호가 아니다"라는 뜻이에요.
                // 번호가 너무 커서 숫자로 못 바꾸면 우리가 낸 UID 가 아니라는 뜻이니, 아무 일도 하지 않고
                // 아래의 새 일정 만들기로 넘어가요.
                } catch (NumberFormatException ignored) { /* Not an ID issued here. */ }
            }
            // 3-6. 새 일정으로 저장해요. ScheduleInput 의 칸은 순서대로 시작 날짜, 끝 날짜, 시작 시각,
            // 끝 시각, 제목, 알림(null = 없음), 나만 보기(true)예요. 가져온 일정은 모두 "나만 보기"로 넣어요.
            // 세 번째 값 key(...)가 요청 번호예요. 같은 UID 면 같은 번호가 되어서 두 번 만들어지지 않아요.
            var result = calendar.createSchedule(user, new ScheduleInput(start, last, a, b, r.title(), null, true), key(r.uid()));
            // 새로 만들었으면 센 숫자를 하나 올려요. (이미 같은 요청 번호의 일정이 있었으면 created 가 false 예요)
            if (result.created()) created++;
        }
        // 4단계. 건너뛴 수는 "전체 - 새로 만든 수"예요.
        return new Counts(created, rows.length - created);
    }
}
