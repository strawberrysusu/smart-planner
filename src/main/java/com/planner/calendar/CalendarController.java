// ====================================================================================
// 이 파일 한눈에 보기: CalendarController.java
// ====================================================================================
// [한마디로]
// 내 캘린더에 관한 주문(요청)을 받는 컨트롤러예요. 한 달 치 보기, 날짜에 라벨 붙이고 떼기,
// 일정 만들기·고치기·지우기를 맡아요. 컨트롤러는 식당의 주문 받는 직원 같은 거예요.
// 주문서(요청)에 빠지거나 잘못 적힌 칸이 없는지 먼저 살피고, 괜찮으면 주방(CalendarService)에
// 넘기고, 결과를 손님(브라우저)에게 전해요.
//
// [왜 필요한가요]
// 이 직원이 없으면 /api/calendar, /api/day-labels, /api/schedules 로 온 주문을 받을 곳이
// 없어서 캘린더 화면이 아무것도 못 해요. 또 잘못된 값이 주방까지 들어가는 것도 여기서 막아요.
//
// [사이트에서 언제 실행되나요]
// 현재 첫 달력은 frontend/src/PlannerApp.tsx예요. 달을 열거나 날짜의 라벨을 바꾸거나 지우거나,
// 일정을 저장하거나 지울 때 실행돼요. 모두 /api 로 시작하는 주소라서 문지기가 먼저 로그인을 확인해요.
// 로그인하지 않았으면 이 파일까지 오지 못해요.
//
// [앞뒤로 이어지는 파일]
// 브라우저 → 문지기들 → 이 파일 → CalendarService(실제 일 처리, DB 바꾸기) → DB
// 이 파일은 DateTexts(날짜·시각 글자 바꾸기), Letters(글자 수 세기), LoginSession(로그인한 회원
// 번호 꺼내기), CalendarResponses(주문서·영수증 양식), CalendarRuleException(규칙 위반 신호)도 써요.
// 휴지통, 검색, 반복, 일정 파일 교환은 각각 trash, search, repeat, ical 폴더의 컨트롤러가 받아요.
//
// [이 파일에 나오는 낯선 말]
// - 요청(request) / 응답(response): 브라우저가 서버에 보내는 "이거 해 주세요" / 서버가 돌려주는 답이에요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 200 잘 됐어요 / 201 새로 만들었어요 /
//   204 잘 됐고 돌려줄 내용은 없어요 / 400 보낸 내용이 잘못됐어요 / 404 그런 것이 없어요 /
//   409 이미 있는 것과 부딪혀요
// - GET / PUT / POST / DELETE: 요청의 종류예요. GET 은 "보여 주세요", POST 는 "새로 만들어 주세요",
//   PUT 은 "고쳐 주세요", DELETE 는 "지워 주세요"예요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - 판 번호(revision): 일정이 고쳐질 때마다 올라가는 번호예요. 화면이 받은 번호와 지금 번호가
//   다르면 "그사이 다른 화면에서 바뀌었다"는 뜻이라 서버가 막아요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 calendar 폴더(패키지)에 있어요. 캘린더(날짜 라벨과 일정)에 관한 코드를 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - LocalDate, LocalTime, YearMonth: 날짜, 시각, "2026-12" 같은 연월을 담는 자바 기본 도구
// - DataIntegrityViolationException: DB 의 약속(예: 겹칠 수 없음)에 걸렸을 때 나는 예외
// - HttpStatus, ResponseEntity: 응답 번호 목록, 그리고 상태 코드와 내용을 함께 담는 응답 상자
// - DeleteMapping, GetMapping, PostMapping, PutMapping: "이 주소로 온 이 종류의 요청은 이 메서드가
//   맡는다"는 이름표들
// - PathVariable, RequestBody, RequestParam: 요청에서 주소 안의 값, 본문 JSON, 주소 뒤의 ?이름=값을
//   꺼내 달라는 이름표들
// - RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표
// - CodeMessageResponse, MessageResponse: 안내 문장(과 짧은 이름)을 담는 영수증 양식
// - LoginSession: 로그인한 회원의 번호를 세션에서 꺼내 주는 도구
// - CalendarResponses 안의 양식들, ScheduleInput(일정 한 건의 값을 담는 상자), Letters(글자 수 도구)
// - HttpServletRequest: 들어온 요청 하나 그 자체를 담은 객체. 세션을 꺼낼 때 써요
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.CodeMessageResponse;
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarResponses.CompletionRequest;
import com.planner.calendar.CalendarResponses.DayLabelRequest;
import com.planner.calendar.CalendarResponses.DayLabelResponse;
import com.planner.calendar.CalendarResponses.ScheduleRequest;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import com.planner.calendar.CalendarService.ScheduleInput;
import com.planner.common.Letters;
import com.planner.calendar.repeat.RepeatService;

import jakarta.servlet.http.HttpServletRequest;

// 내 캘린더 요청을 받는 곳이에요. 로그인한 사람만 들어와요 (문지기가 먼저 확인해요).
// 모든 메서드는 회원 번호를 세션에서 꺼내고, 그 회원의 줄만 읽고 고쳐요.
// 여기서는 입력을 검사하고 답을 만들기만 해요.
// DB 를 바꾸는 실제 일(잠금 포함)은 CalendarService 가 해요.
//
// @RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요.
// 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어서 창구로 등록해 줘요.
// 이 이름표를 떼면 아래 주소들을 맡는 곳이 없어져요.
@RestController
public class CalendarController {

    // 판 번호 없이 온 고치기·지우기에 돌려줄 안내 문장이에요.
    // (판 번호를 보내기 전의 옛 화면이 열려 있는 경우예요.) 여러 메서드가 같이 써서 한 곳에 뒀어요.
    // (문법) private 은 이 클래스 안에서만 쓸 수 있다는 뜻이고, static final 은 바꿀 수 없는 공용 값이에요.
    private static final String OLD_SCREEN = "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.";

    // 실제 일을 하는 주방이에요. 아래 생성자에서 스프링이 넣어 줘요.
    private final CalendarService calendarService;

    // 스프링이 이 컨트롤러를 만들 때 CalendarService 를 찾아서 여기에 넣어 줘요(생성자 주입).
    // 그래서 우리 코드에는 new CalendarService() 라는 줄이 없어요.
    private final RepeatService repeatService;

    public CalendarController(CalendarService calendarService, RepeatService repeatService) {
        this.calendarService = calendarService;
        this.repeatService = repeatService;
    }

    // ------------------------------------------------------------------------------
    // month: 한 달 치 내 캘린더 보기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 라벨 목록, 날짜별 라벨, 그 달의 일정을 한 번에 돌려줘요.
    //   여러 날에 걸친 일정(기간 일정)은 그 달과 겹치기만 하면 한 번만 담고,
    //   원래 시작일과 종료일을 같이 보내요 (CalendarResponses 의 MonthResponse 설명).
    // [언제 불리나요] 캘린더 화면이 달을 열 때. 예: GET /api/calendar?month=2026-12
    // [받는 것] month = "2026-12" 같은 글자 (주소 뒤의 ?month=...), httpRequest = 들어온 요청
    // [돌려주는 것] 잘 됐으면 200 과 MonthResponse. 달 모양이 틀렸으면 400 과 안내 문장.
    //
    // (문법) ResponseEntity<?> 의 ? 는 "안에 담기는 것의 종류가 상황마다 다르다"는 뜻이에요.
    // 잘 됐을 때는 달 정보, 안 됐을 때는 안내 문장이 담겨요.
    // @RequestParam(required = false): 주소 뒤의 ?month=값 을 꺼내 달라는 표시예요.
    // required = false 는 "없어도 에러로 막지 말고 null 로 달라"는 뜻이라, 없을 때의 답을 우리가 정해요.
    @GetMapping("/api/calendar")
    public ResponseEntity<?> month(@RequestParam(required = false) String month, HttpServletRequest httpRequest) {
        // 글자 "2026-12" 를 연월 값으로 바꿔요. 모양이 틀리면 null 이 돌아와요.
        YearMonth yearMonth = DateTexts.parseMonth(month);
        // (문법) == null 은 "비어 있다"를 확인해요. 틀린 모양이면 주방에 묻지 않고 바로 400 으로 답해요.
        if (yearMonth == null) {
            return badRequest("month 는 2026-12 같은 모양이어야 합니다.");
        }
        // 세션에서 지금 로그인한 회원의 번호를 꺼내요. 이 번호의 줄만 읽으려고요.
        Long userId = LoginSession.getUserId(httpRequest);
        // 주방에 그 달 치를 만들어 달라고 하고, 200(잘 됐어요)과 함께 돌려줘요.
        return ResponseEntity.ok(calendarService.month(userId, yearMonth));
    }

    // ------------------------------------------------------------------------------
    // setDayLabel: 날짜에 라벨 붙이기
    // ------------------------------------------------------------------------------
    // [하는 일] 날짜에 라벨을 붙여요. 이미 붙어 있으면 바꿔요.
    // [언제 불리나요] 캘린더 화면에서 날짜의 라벨을 고를 때.
    //   예: PUT /api/day-labels/2026-12-09 {"labelId":5,"previousLabelId":0}
    // [받는 것] date = 주소 안의 날짜, request = 본문의 라벨 번호와 이전 라벨 번호
    //   previousLabelId = 화면이 그 날짜에 보던 라벨 (없었으면 0).
    // [돌려주는 것] 잘 됐으면 200 과 날짜·라벨. 그사이 다른 화면에서 바뀌었으면 409,
    //   previousLabelId 를 보내지 않은 예전 화면은 400.
    //
    // (문법) @PathVariable: 주소 안의 {date} 자리 값(예: 2026-12-09)을 꺼내 달라는 표시예요.
    // @RequestBody: 요청 본문의 JSON 을 자바 객체(DayLabelRequest)로 바꿔서 넣어 달라는 표시예요.
    @PutMapping("/api/day-labels/{date}")
    public ResponseEntity<?> setDayLabel(@PathVariable String date, @RequestBody DayLabelRequest request,
            HttpServletRequest httpRequest) {
        // 1단계. 입력 검사. 날짜 글자가 올바른지, 라벨 번호가 있는지, 이전 라벨 번호가 있는지 봐요.
        LocalDate labelDate = DateTexts.parseDate(date);
        if (labelDate == null) {
            return badRequest("날짜가 올바르지 않습니다.");
        }
        if (request == null || request.labelId() == null) {
            return badRequest("라벨을 다시 골라 주세요.");
        }
        // 이전 라벨 번호가 없으면 비교 값을 아직 보내지 않던 옛 화면이에요.
        if (request.previousLabelId() == null) {
            return badRequest(OLD_SCREEN);
        }
        Long userId = LoginSession.getUserId(httpRequest);

        // 2단계. 주방에 붙여 달라고 해요. 규칙에 걸리면 예외가 날아와요.
        // (문법) try { ... } catch (...) { ... } 는 "일단 해 보고, 문제 신호가 오면 아래에서 받는다"예요.
        DayLabel dayLabel;
        try {
            dayLabel = calendarService.setDayLabel(userId, labelDate, request);
        } catch (CalendarRuleException e) {
            // 그사이 다른 화면에서 라벨이 바뀐 경우(409) 등 규칙에 걸렸을 때예요. 맨 아래 ruleBroken 이 답을 만들어요.
            return ruleBroken(e);
        } catch (DataIntegrityViolationException e) {
            // 같은 날짜에 줄이 두 개 생기려 한 경우예요.
            // (회원 줄 잠금으로 차례로 처리하므로 거의 없지만, DB 약속이 마지막으로 막아요.)
            return ResponseEntity.status(HttpStatus.CONFLICT).body(new MessageResponse("잠시 후 다시 눌러 주세요."));
        }
        // 3단계. 내 라벨이 아니거나, 그사이 설정에서 지워진 라벨이면 null 이에요.
        if (dayLabel == null) {
            return badRequest("라벨을 다시 골라 주세요.");
        }
        // 잘 됐어요. DB 카드(DayLabel)를 영수증 양식으로 바꿔서 200 과 함께 돌려줘요.
        return ResponseEntity.ok(DayLabelResponse.from(dayLabel));
    }

    // ------------------------------------------------------------------------------
    // clearDayLabel: 날짜의 라벨 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 날짜에 붙은 라벨을 떼요. 화면이 그 날짜에 보던 라벨 번호를 같이 보내요.
    // [언제 불리나요] 캘린더 화면에서 날짜의 라벨을 지울 때. 예: DELETE /api/day-labels/2026-12-09?labelId=5
    // [받는 것] date = 주소 안의 날짜, labelId = 화면이 보던 라벨 번호 (주소 뒤의 ?labelId=...)
    // [돌려주는 것] 잘 됐으면 204(잘 됐고 돌려줄 내용은 없어요).
    //   지금 붙은 라벨이 그것과 다르면(다른 화면에서 바꿈) 떼지 않고 409,
    //   보내지 않은 예전 화면은 400.
    @DeleteMapping("/api/day-labels/{date}")
    public ResponseEntity<?> clearDayLabel(@PathVariable String date, @RequestParam(required = false) Long labelId,
            @RequestParam(defaultValue = "") List<Long> extraLabelIds,
            @RequestParam(required = false) String previousCustomRevision, HttpServletRequest httpRequest) {
        // 날짜 글자와 라벨 번호가 제대로 왔는지 먼저 봐요. 위의 setDayLabel 과 같은 방식이에요.
        LocalDate labelDate = DateTexts.parseDate(date);
        if (labelDate == null) {
            return badRequest("날짜가 올바르지 않습니다.");
        }
        if (labelId == null) {
            return badRequest(OLD_SCREEN);
        }
        // 주방에 떼 달라고 해요. 회원 번호를 꺼내는 줄을 호출 안에 바로 넣었어요.
        // 화면이 보던 라벨과 지금 라벨이 다르면 주방이 예외를 던지고, 아래에서 받아 답으로 바꿔요.
        try {
            calendarService.clearDayLabel(LoginSession.getUserId(httpRequest), labelDate, labelId,
                    extraLabelIds, previousCustomRevision);
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
        // 204: 잘 됐고 돌려줄 내용은 없어요. build() 는 내용 없는 응답을 완성해요.
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------------------
    // createSchedule: 일정 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 일정을 새로 만들어요. "나만 보기"를 보내지 않으면 팀원에게 공유하는 일정이에요.
    //   종료 날짜(endDate)를 보내면 여러 날에 걸친 기간 일정이 돼요.
    //   메모, 주소, 회의 주소, 색 같은 부가 내용도 같이 받아요 (아래 inputOf 참고).
    // [언제 불리나요] 캘린더 화면에서 일정을 저장할 때.
    //   POST /api/schedules 또는 POST /api/schedules/range (둘 다 이 메서드가 맡아요)
    //   주소가 둘인 까닭: 새 화면은 /range 를 불러요. 종료 날짜를 모르는 구 서버가 새 화면의
    //   요청을 받으면 종료 날짜를 빼고 하루짜리 일정을 만든 뒤 성공으로 답할 수 있어요.
    //   새 화면이 /range 를 부르면 그런 구 서버에서는 성공 응답을 받지 않아요.
    // [받는 것] request = 날짜, 시각, 제목, 알림, "나만 보기", 요청 번호가 든 주문서
    //   requestId(요청 번호)를 같이 보내면, 같은 번호로 먼저 만든 일정이 있을 때
    //   새로 만들지 않고 그 일정을 200 으로 돌려줘요.
    // [돌려주는 것] 새로 만들었으면 201(새로 만들었어요), 먼저 만든 것을 돌려줬으면 200.
    //   입력이 틀렸거나 규칙에 걸렸으면 400.
    // 요청 번호가 있는 까닭 (독립 리뷰 C3): 답을 못 받고 다시 누르면 같은 일정이 두 개 생겼어요.
    // [예로 따라가 보기]
    //   네트워크가 끊겨 답을 못 받은 손님이 "저장"을 한 번 더 눌렀다면
    //   1) 두 번 다 같은 요청 번호가 실려 와요.
    //   2) 주방은 그 번호로 먼저 만든 일정이 있는 것을 보고 새로 만들지 않아요.
    //   3) 그 일정이 200 으로 돌아가서, 같은 일정이 두 개 생기지 않아요.
    //
    // (문법) @PostMapping({ "A", "B" }) 처럼 주소를 중괄호로 여러 개 적으면, 그중 어느 주소로
    // 온 POST 요청이든 이 메서드가 맡아요.
    // [직접 따라가기] ui/components/EventModal.tsx에서 '치과 예약' 입력 → handleSubmit이 onSave를 불러요.
    // PlannerApp.tsx에서 '/api/schedules/range'를 검색해 POST를 찾으세요. api.ts가 요청을 보낸 뒤
    // 아래 메서드가 받아요. 화면에서 그린 입력 칸과 서버의 request는 다른 물건이에요.
    // 둘 사이에 오가는 것은 날짜·제목 등의 값이에요. 저장할 주인의 번호는 서버에서 로그인 정보로 찾아요.
    @PostMapping({ "/api/schedules", "/api/schedules/range" })
    public ResponseEntity<?> createSchedule(@RequestBody ScheduleRequest request, HttpServletRequest httpRequest) {
        // 1단계. 입력 검사. 아래 validate 가 문제 문장을 돌려주면 error 에 담아 둬요.
        String error = validate(request);
        // 요청 번호가 왔다면 모양이 맞는지도 봐요. (문법) ! 는 "아니다", && 는 "그리고"예요.
        if (error == null && request.requestId() != null && !isRequestId(request.requestId())) {
            error = "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.";
        }
        if (error != null) {
            return badRequest(error);
        }
        Long userId = LoginSession.getUserId(httpRequest);
        // 2단계. 주방에 만들어 달라고 해요.
        try {
            // Boolean.TRUE.equals(...) 는 "나만 보기"가 켜져 있을 때만 true 예요. 비었으면(null) false, 즉 공유예요.
            CalendarService.Created result = calendarService.createSchedule(userId,
                    inputOf(request, Boolean.TRUE.equals(request.privateToMe())), request.requestId(),
                    Boolean.TRUE.equals(request.preventDuplicate()));
            // 새로 만들었으면 201, 먼저 만든 것을 찾아 돌려주는 것이면 200 이에요.
            HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
            return ResponseEntity.status(status).body(ScheduleResponse.from(result.schedule()));
        } catch (CalendarRuleException e) {
            // 알릴 시각이 이미 지남, 하루 50개 (400)
            // 기간이 맞지 않는 경우(종료 날짜가 시작보다 빠름 등)와 메모·주소 같은 부가 내용이
            // 너무 길거나 모양이 틀린 경우도 400 으로 여기에 와요.
            return ruleBroken(e);
        } catch (DataIntegrityViolationException e) {
            // 같은 요청 번호가 거의 같은 순간에 두 번 와서 DB 의 "한 번호 한 줄" 약속에 걸린 경우예요
            // (회원 줄 잠금이 있어 거의 없어요).
            // 먼저 만든 일정을 찾아서 돌려줘요. 요청 번호가 없는데 걸렸으면 다른 까닭이므로
            // 그대로 던져요 (500, 로그에 남음).
            Schedule earlier = request.requestId() == null ? null : calendarService.findByRequestId(userId, request.requestId());
            if (earlier == null) {
                throw e;
            }
            return ResponseEntity.ok(ScheduleResponse.from(earlier));
        }
    }

    // 요청 번호 모양을 검사해요. 영문·숫자·- 만, 1~64자예요 (화면은 crypto.randomUUID() 의 36자를 보내요).
    // text.length() <= REQUEST_ID_MAX 는 길이 제한을, matches(...) 는 "영문 대소문자, 숫자, -"만
    // 한 글자 이상 있는지를 봐요. 둘 다 맞아야 true 예요.
    public record NewSeries(ScheduleRequest schedule, RepeatService.Registration repeat) {}

    // 구 서버가 반복 조건을 무시하고 한 건만 저장하지 않도록 기존 등록과 경로를 나눠요.
    @PostMapping("/api/schedules/series")
    public ResponseEntity<?> createSeries(@RequestBody NewSeries body, HttpServletRequest httpRequest) {
        ScheduleRequest request = body.schedule();
        String error = validate(request);
        if (error != null) return badRequest(error);
        if (request.privateToMe() == null || request.endDate() == null) return badRequest(OLD_SCREEN);
        try {
            var result = repeatService.register(LoginSession.getUserId(httpRequest),
                    inputOf(request, request.privateToMe()), request.requestId(), body.repeat());
            return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                    .body(ScheduleResponse.from(result.schedule()));
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
    }

    private static boolean isRequestId(String text) {
        return text.length() <= Schedule.REQUEST_ID_MAX && text.matches("[A-Za-z0-9-]+");
    }

    // ------------------------------------------------------------------------------
    // updateSchedule: 일정 고치기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 일정을 고쳐요. 화면이 받은 판 번호(revision)와 "나만 보기"를 꼭 같이 보내야 해요.
    // [언제 불리나요] 캘린더 화면에서 일정을 고쳐서 저장할 때.
    //   예: PUT /api/schedules/12 또는 PUT /api/schedules/range/12 (둘 다 이 메서드가 맡아요.
    //   /range 가 따로 있는 까닭은 위 createSchedule 설명과 같아요)
    // [받는 것] id = 주소 안의 일정 번호, request = 고친 값이 든 주문서
    // [돌려주는 것] 잘 됐으면 200 과 고친 일정. 내 일정이 아니면 없는 것처럼 404,
    //   그사이 다른 화면에서 바뀌었으면 409 (code: SCHEDULE_CHANGED).
    @PutMapping({ "/api/schedules/{id}", "/api/schedules/range/{id}" })
    public ResponseEntity<?> updateSchedule(@PathVariable Long id, @RequestBody ScheduleRequest request,
            HttpServletRequest httpRequest) {
        // 1단계. 입력 검사. 일정 만들 때와 같은 검사에 더해, 고칠 때만 꼭 필요한 두 칸을 봐요.
        String error = validate(request);
        // 판 번호가 없으면 낡은 화면이에요.
        if (error == null && request.revision() == null) {
            error = OLD_SCREEN;
        }
        // "나만 보기"가 빠지면 공유로 볼 수 없어요. 숨겨 둔 일정이 팀원에게 보일 수 있어서 400 으로 돌려보내요.
        if (error == null && request.privateToMe() == null) {
            error = "나만 보기를 켤지 끌지 다시 골라 주세요.";
        }
        if (error != null) {
            return badRequest(error);
        }
        // 2단계. 주방에 고쳐 달라고 해요. 판 번호가 다르거나 내 일정이 아니면 예외가 날아와요.
        try {
            Schedule updated = calendarService.updateSchedule(LoginSession.getUserId(httpRequest), id,
                    request.revision(), inputOf(request, request.privateToMe()));
            return ResponseEntity.ok(ScheduleResponse.from(updated));
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
    }

    // ------------------------------------------------------------------------------
    // completeSchedule: 일정 완료하기와 완료 취소하기
    // ------------------------------------------------------------------------------
    // 예: PUT /api/schedules/12/completion {"completed":true,"revision":3}
    // 처음 완료할 때 스푼을 주고, 받은 스푼과 지금 현황을 함께 돌려줘요.
    @PutMapping("/api/schedules/{id}/completion")
    public ResponseEntity<?> completeSchedule(@PathVariable Long id, @RequestBody CompletionRequest request,
            HttpServletRequest httpRequest) {
        if (request.completed() == null || request.revision() == null) {
            return badRequest(OLD_SCREEN);
        }
        try {
            return ResponseEntity.ok(calendarService.completeSchedule(LoginSession.getUserId(httpRequest), id,
                    request.revision(), request.completed()));
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
    }

    // ------------------------------------------------------------------------------
    // deleteSchedule: 일정 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 일정을 지워요. 화면이 받은 판 번호를 같이 보내요.
    //   일정은 완전히 사라지지 않고 휴지통으로 옮겨져요 (CalendarService 의 deleteSchedule 메서드).
    // [언제 불리나요] 캘린더 화면에서 일정을 지울 때. 예: DELETE /api/schedules/12?revision=3
    // [받는 것] id = 주소 안의 일정 번호, revision = 화면이 받은 판 번호 (주소 뒤의 ?revision=...)
    // [돌려주는 것] 잘 됐으면 204. 내 일정이 아니면 없는 것처럼 404,
    //   그사이 다른 화면에서 바뀌었으면 409. 판 번호가 없으면 400.
    @DeleteMapping("/api/schedules/{id}")
    public ResponseEntity<?> deleteSchedule(@PathVariable Long id, @RequestParam(required = false) Long revision,
            HttpServletRequest httpRequest) {
        // 판 번호가 없는 옛 화면의 요청은 받지 않아요.
        if (revision == null) {
            return badRequest(OLD_SCREEN);
        }
        // 주방에 지워 달라고 해요. 규칙에 걸리면 예외가 날아와요.
        try {
            calendarService.deleteSchedule(LoginSession.getUserId(httpRequest), id, revision);
        } catch (CalendarRuleException e) {
            return ruleBroken(e);
        }
        return ResponseEntity.noContent().build();
    }

    // validate: 일정 입력값 검사. 문제가 있으면 안내 문장을, 없으면 null 을 돌려줘요.
    // 위에서부터 차례로 보고, 처음 걸린 문제의 문장 하나만 돌려줘요.
    private String validate(ScheduleRequest request) {
        // 1단계. 날짜. 주문서가 비었거나 날짜 글자를 읽을 수 없으면 안 돼요.
        if (request == null || DateTexts.parseDate(request.date()) == null) {
            return "날짜가 올바르지 않습니다.";
        }
        // 종료 날짜는 비워 둬도 되지만(하루짜리 일정), 적었다면 읽을 수 있는 날짜여야 해요.
        if (request.endDate() != null && DateTexts.parseDate(request.endDate()) == null) {
            return "종료 날짜가 올바르지 않습니다.";
        }
        // 2단계. 시작 시각. 비어 있어도, 모양이 틀려도 안 돼요. (isBlank() 는 빈칸만 있어도 true 예요.)
        if (request.startTime() == null || request.startTime().isBlank()) {
            return "시작 시각을 입력해 주세요.";
        }
        if (DateTexts.parseTime(request.startTime()) == null) {
            return "시작 시각이 올바르지 않습니다. (00:00 ~ 23:59)";
        }
        // 3단계. 끝나는 시각. 비워 둬도 되지만, 적었다면 모양이 맞아야 해요.
        boolean hasEnd = request.endTime() != null && !request.endTime().isBlank();
        // 여기서는 시각의 모양만 봐요. 시작과 끝 중 어느 쪽이 앞서는지는 서비스에서 실제 종료 날짜와
        // 함께 검사해요. 같은 날 일정은 끝이 더 늦어야 하고, 종료 날짜 없는 예전 방식은 밤샘 일정
        // (22:00 ~ 07:00)도 가능해서, 종료 날짜를 모르는 여기서는 판단할 수 없어요.
        // 구버전 화면이 보내는 PUT 은 종료 날짜를 생략할 수 있어서 더 그래요.
        if (hasEnd && DateTexts.parseTime(request.endTime()) == null) {
            return "끝나는 시각이 올바르지 않습니다. (00:00 ~ 23:59)";
        }
        // 4단계. 제목. 보이지 않는 글자를 빼고 앞뒤 빈칸을 뗀 뒤(Letters.clean) 검사하고 그대로 저장해요.
        // 빈칸·보이지 않는 글자로만 된 제목은 받지 않아요 (독립 리뷰 E5: 팀원에게 제목 없는 일정이 보였어요).
        // == null은 '전달된 제목 값이 없나?', ||는 '둘 중 하나라도 참인가?', !는 참과 거짓을 뒤집어요.
        // 왼쪽부터 확인해서 이미 참이면 오른쪽을 실행하지 않아요. 그래서 없는 값에 clean을 호출하지 않아요.
        // "   "는 null과 달라요. 문자열이 있으므로 오른쪽도 검사해요. 정리하면 빈 글자라서 아래에서 거절돼요.
        if (request.title() == null || !Letters.hasVisible(Letters.clean(request.title()))) {
            return "일정 제목을 입력해 주세요.";
        }
        // Letters.count는 정리한 글자의 유니코드 코드 포인트 수를 세요. '가' 50개는 통과하고 51개는 거절돼요.
        // 자바 실습의 length()와 차이도 보세요. 😀 하나는 length()로 2, 여기서는 1이에요.
        // 여러 기호를 이어 만든 가족 이모지처럼 화면에 하나로 보여도 여러 개로 세는 경우가 있어요.
        if (Letters.count(Letters.clean(request.title())) > 50) {
            return "일정 제목은 50자 이하여야 합니다.";
        }
        // 5단계. 알림은 비워 두거나(알림 없음) 정해 둔 값 중 하나여야 해요.
        // 정해 둔 값은 Schedule 의 REMIND_CHOICES 에 있어요 (5, 10, 30, 60, 1440분 전).
        if (request.remindMinutes() != null && !Schedule.REMIND_CHOICES.contains(request.remindMinutes())) {
            return "알림 시각을 다시 골라 주세요.";
        }
        // 문제가 하나도 없었으니 null 을 돌려줘요. 호출한 곳은 null 이면 통과로 봐요.
        return null;
    }

    // 검사를 통과한 글자 값을 날짜·시각 값으로 바꿔서, 주방에 넘길 상자(ScheduleInput)에 담아요.
    // validate 를 통과했으므로 날짜·시각은 모양이 맞아요. 제목은 Letters.clean 으로 정리한 것을 담아요.
    // 종료 날짜가 비어 있으면 parseDate 가 null 을 돌려줘서 그대로 "종료 날짜 없음"이 돼요.
    // 마지막 칸 request.details() 는 메모·메모 공유 여부·주소·회의 주소·색을 묶은 부가 내용이에요
    // (CalendarResponses 의 ScheduleRequest 안). 길이나 회의 주소 모양이 틀리면 이 묶음을
    // 만들 때 CalendarRuleException 이 나요. 그래서 이 메서드는 호출한 쪽의 try 안에서 불려요.
    private ScheduleInput inputOf(ScheduleRequest request, boolean privateToMe) {
        return new ScheduleInput(DateTexts.parseDate(request.date()), DateTexts.parseDate(request.endDate()),
                DateTexts.parseTime(request.startTime()),
                endTimeOf(request), Letters.clean(request.title()), request.remindMinutes(), privateToMe, request.details(), request.labelIds());
    }

    // 끝나는 시각 글자를 시각 값으로 바꿔요. 비어 있으면 null 이에요.
    private LocalTime endTimeOf(ScheduleRequest request) {
        if (request.endTime() == null || request.endTime().isBlank()) {
            return null;
        }
        return DateTexts.parseTime(request.endTime());
    }

    // 400(보낸 내용이 잘못됐어요)과 안내 문장 하나를 담은 응답을 만들어요. 위 메서드들이 같이 써요.
    // 화면에는 {"message":"..."} 모양으로 가요.
    private ResponseEntity<MessageResponse> badRequest(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(message));
    }

    // 일정 규칙에 걸렸을 때의 답을 만들어요. code 가 있으면 같이 보내요
    // (예: {"message":"...","code":"SCHEDULE_CHANGED"}).
    // 상태 코드(404, 409, 400 등)와 안내 문장은 예외 안에 들어 있어서 그대로 꺼내 써요.
    private ResponseEntity<?> ruleBroken(CalendarRuleException e) {
        // code 가 없으면 문장만 담은 영수증(MessageResponse)으로 답해요.
        if (e.getCode() == null) {
            return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
        }
        // code 가 있으면 화면이 할 일을 고를 수 있게 문장과 code 를 함께 담아요.
        return ResponseEntity.status(e.getStatus()).body(new CodeMessageResponse(e.getMessage(), e.getCode()));
    }

}
