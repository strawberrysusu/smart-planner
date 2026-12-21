package com.planner.calendar.repeat;

import org.springframework.web.bind.annotation.*;
import com.planner.auth.LoginSession;
import com.planner.calendar.CalendarResponses.ScheduleResponse;
import jakarta.servlet.http.HttpServletRequest;

// @ 로 시작하는 이름표를 보고 스프링이 알맞은 메서드(일을 하는 코드 묶음)를 찾아요.
// @RestController 는 결과를 응답으로 보내는 창구, @RequestMapping 은 공통 주소를 적은 이름표예요.
// 예를 들어 /api/calendar/repeat/42 로 오면 {id} 자리에 42가 들어 있어요.
@RestController
@RequestMapping("/api/calendar/repeat/{id}")
public class RepeatController {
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
}
