// ====================================================================================
// 이 파일 한눈에 보기: RepeatController.java
// ====================================================================================
// [한마디로]
// 달력의 "반복 일정"에서 온 요청을 받는 창구예요. 식당에서 같은 예약 번호를 보여 줘도
// "내용을 볼게요", "매주 예약할게요", "남은 날을 취소할게요"에 따라 직원이 할 일이 달라져요.
//
// [사이트에서 언제 실행되나요]
// 일정 도구에서 내 일정을 고르면 현재 상태를 읽어요. "반복 적용"은 새 회차를 만들고
// "반복 회차 관리"에서는 이미 만든 회차의 일부 또는 전부를 바꾸거나 지울 수 있어요.
//
// [앞뒤로 이어지는 파일]
// 화면의 RepeatPanel.tsx → 이 파일 → RepeatService → 날짜 계산은 RepeatRule,
// 일정 쓰기는 CalendarService 가 맡아요. 결과는 거꾸로 돌아가 화면에 처리 건수로 보여요.
//
// [이 파일에 나오는 낯선 말]
// - 컨트롤러(Controller)는 주문을 받아 담당자에게 건네요. 서비스(Service)는 주방에서 규칙대로 처리해요.
// - 요청은 브라우저가 보내는 부탁, 응답은 서버가 돌려주는 결과예요. 둘 다 주소와 함께 읽어 보세요.
// - id 는 대상 일정의 번호, requestId 는 한 번의 부탁에 붙인 번호, version 은 읽었을 때의 상태를 표시해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// package 는 이 코드가 속한 묶음이에요. 끝의 repeat 는 반복 일정을 뜻해요.
package com.planner.calendar.repeat;

// import 는 다른 곳에서 만든 도구를 이름으로 쓰겠다는 표시예요.
// LoginSession 은 로그인한 사람을 찾고, ResponseEntity 는 응답 번호와 내용을 한데 담아요.
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarRuleException;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import jakarta.servlet.http.HttpServletRequest;

// @ 로 시작하는 이름표를 보고 스프링이 알맞은 메서드(일을 하는 코드 묶음)를 찾아요.
// @RestController 는 결과를 응답으로 보내는 창구, @RequestMapping 은 공통 주소를 적은 이름표예요.
// 예를 들어 /api/calendar/repeat/42 로 오면 {id} 자리에 42가 들어 있어요.
@RestController
@RequestMapping("/api/calendar/repeat/{id}")
class RepeatController {
    // private 은 여기서만 쓰고 final 은 한 번 연결한 서비스가 바뀌지 않는다는 뜻이에요.
    // 생성자(클래스와 이름이 같은 부분)로 스프링이 건네준 service 를 this.service 에 보관해요.
    private final RepeatService service;
    private final OccurrenceEditService edits;

    RepeatController(RepeatService service, OccurrenceEditService edits) {
        this.service = service;
        this.edits = edits;
    }

    // view 는 GET(조회) 요청을 받아요. @PathVariable 은 주소에서 42를 꺼내 숫자 Long 으로 읽어요.
    // r 은 요청을 담은 상자예요. 여기서 로그인한 사람의 번호를 꺼내 일정 번호와 함께 넘겨요.
    // 돌아온 View 에는 현재 제목, 반복 여부, 다음 작업에 필요한 version 등이 들어 있어요.
    @GetMapping public RepeatService.View view(@PathVariable Long id,HttpServletRequest r) { return service.view(LoginSession.getUserId(r),id); }

    // create 는 POST(생성) 요청을 받아요. @RequestBody 는 요청 본문의 글자를 Create 양식으로 바꿔요.
    // 예를 들어 12월 1일 일정에 매일, 3일까지를 선택하면 원본까지 합쳐 3회예요.
    @PostMapping public RepeatService.Result create(@PathVariable Long id,@RequestBody RepeatService.Create body,HttpServletRequest r) {
        // 실제로 만드는 곳은 서비스예요. return 으로 돌려준 Result 는 화면에 {"affected":3}처럼 전달돼요.
        return service.create(LoginSession.getUserId(r),id,body);
    }

    @PutMapping("/edit")
    public ScheduleResponse edit(@PathVariable Long id, @RequestBody OccurrenceEditService.Edit body,
            HttpServletRequest request) {
        return edits.edit(LoginSession.getUserId(request), id, body);
    }

    // change 는 PUT(변경) 요청을 받아요. Change 안에 수정 또는 삭제와 적용 범위가 들어 있어요.
    // 예를 들어 위의 2일 일정에서 "이번부터" 삭제를 고르면 2일과 3일이 대상이에요.
    @PutMapping public RepeatService.Result change(@PathVariable Long id,@RequestBody RepeatService.Change body,HttpServletRequest r) {
        return service.change(LoginSession.getUserId(r),id,body);
    }

    // rule 은 달력 규칙에 어긋나서 처리가 멈추면 불려요. 예외란 이렇게 문제를 알리는 신호예요.
    // <?> 는 내용의 구체적인 자료형을 여기서 하나로 지정하지 않았다는 뜻이에요.
    @ExceptionHandler(CalendarRuleException.class) ResponseEntity<?> rule(CalendarRuleException e) {
        // 예를 들어 다른 창에서 이미 일정을 고쳤으면 상태 번호 409와 다시 불러오라는 설명을 보내요.
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }
}
