// ====================================================================================
// 이 파일 한눈에 보기: ExtraReminderController.java
// ====================================================================================
// [이 화면에서 서버까지]
// '일정 도구 → 추가 알림'을 열거나 체크 표시를 바꿀 때 브라우저가 찾아오는 창구예요.
// frontend/src/review/RemindersPanel.tsx가 주소와 요청 종류를 정해 보내면 이 파일이
// 로그인한 사람과 일정 번호를 확인할 수 있도록 ExtraReminderSettings에 넘겨요.
//
// [하나의 화면에 요청이 세 종류인 이유]
// 7번 회의를 예로 들면, 열 때는 지금 선택한 값을 읽고(GET), 하루 전에 체크하면 1440분 전
// 한 건을 켜고(PUT), 체크를 풀면 그 한 건을 꺼요(DELETE). 일정 자체는 그대로 있어요.
// 세 경우 모두 성공하면 현재 기본 알림과 추가 알림 목록을 돌려줘요. 화면은 그 값으로 다시 그려요.
//
// [먼저 알아 둘 말]
// 요청은 브라우저가 보내는 부탁, 응답은 서버가 돌려주는 답이에요. API는 어떤 주소에 무슨
// 부탁을 하면 어떤 모양의 답을 주는지 정한 약속이에요. 컨트롤러는 그 부탁을 받는 클래스예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일이 들어 있는 자바 묶음(패키지)은 notification이에요.
package com.planner.notification;

// import로 다른 파일의 도구를 가져와요. LoginSession에서 현재 로그인한 사람을 알아내고,
// HttpServletRequest에는 브라우저가 보낸 한 번의 요청 정보가 담겨 있어요.
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarRuleException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// @RestController를 보고 스프링이 이 클래스를 요청을 받을 창구로 등록해요.
// @RequestMapping은 아래 메서드가 공통으로 쓸 주소예요. {id}는 일정 번호가 들어갈 자리예요.
// 정상적으로 돌려준 Settings는 스프링이 JSON(이름과 값을 짝지은 글)으로 바꿔 보내요.
@RestController
@RequestMapping("/api/schedules/{id}/extra-reminders")
class ExtraReminderController {
    // private은 이 안에서만 쓰고 final은 처음 넣은 담당자를 다른 것으로 갈아 끼우지 않는다는 뜻이에요.
    private final ExtraReminderSettings settings;
    // 스프링이 이 창구를 만들 때 실제 설정을 처리할 객체를 건네줘요. 이 과정을 생성자 주입이라고 해요.
    ExtraReminderController(ExtraReminderSettings settings) { this.settings = settings; }

    // GET /api/schedules/7/extra-reminders로 열면 @PathVariable이 주소의 7을 id에 넣어 줘요.
    // Long은 큰 정수예요. 7은 일정 번호예요. 회원 번호는 로그인 확인을 마친 요청에서 따로 꺼내요.
    // 예를 들어 기본이 10분 전이고 하루 전도 골랐다면 primaryMinutes는 10, extraMinutes는 [1440]이에요.
    @GetMapping
    ExtraReminderSettings.Settings list(@PathVariable Long id, HttpServletRequest request) {
        return settings.list(LoginSession.getUserId(request), id);
    }

    // PUT /api/schedules/7/extra-reminders/1440은 7번 일정의 하루 전 알림을 켜 달라는 뜻이에요.
    // minutes에는 주소 끝의 1440이 정수(int)로 들어와요. 마지막 true가 '켜기'예요.
    // 허용된 분 수인지, 이미 같은 설정이 있는지는 아래에서 부르는 settings.set이 확인해요.
    @PutMapping("/{minutes}")
    ExtraReminderSettings.Settings add(@PathVariable Long id, @PathVariable int minutes, HttpServletRequest request) {
        return settings.set(LoginSession.getUserId(request), id, minutes, true);
    }

    // DELETE /api/schedules/7/extra-reminders/1440은 같은 설정을 꺼요. 마지막 인자만 false예요.
    // 10분 전 같은 다른 항목은 건드리지 않아요. 기본 알림을 바꾸려면 일정 수정 화면을 써요.
    @DeleteMapping("/{minutes}")
    ExtraReminderSettings.Settings remove(@PathVariable Long id, @PathVariable int minutes, HttpServletRequest request) {
        return settings.set(LoginSession.getUserId(request), id, minutes, false);
    }

    // 설정 담당자가 규칙을 어긴 요청을 발견해 CalendarRuleException을 던지면 스프링이 여기로 보내요.
    // 예를 들어 지원하지 않는 13분 전은 400, 내 일정에서 찾을 수 없는 번호는 404예요.
    // ResponseEntity는 상태 번호와 본문을 함께 담아요. 본문의 message가 화면에 보여 줄 이유예요.
    @ExceptionHandler(CalendarRuleException.class)
    ResponseEntity<MessageResponse> rule(CalendarRuleException e) {
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }
}
