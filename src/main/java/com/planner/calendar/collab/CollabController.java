// ====================================================================================
// 이 파일 한눈에 보기: CollabController.java
// ====================================================================================
// [한마디로]
// 팀원과 시간을 맞추는 요청을 받는 창구예요. 식당 직원이 "같이 갈 분은 누구세요?",
// "언제가 좋으세요?"라고 물은 뒤 주방에 전달하고, 가능한 시간이나 참석 여부를 알려 주는 역할이에요.
//
// [사이트에서 언제 실행되나요]
// 일정 도구에서 팀원 목록과 받은 초대를 열거나, 부재중을 켜거나, 빈 시간을 찾고 초대를 주고받을 때예요.
// 예를 들어 "공통 30분 빈 시간 찾기"를 누르면 아래 slots 가 날짜와 팀원 번호들을 받아요.
//
// [앞뒤로 이어지는 파일]
// TeamToolsPanel.tsx → 이 파일 → CollabService(팀과 일정 확인, 시간 계산) → 이 파일 → 화면.
// 이 창구는 로그인한 사람을 확인해 넘겨요. 실제로 같은 팀인지와 일정의 주인이 맞는지는 서비스가 확인해요.
//
// [이 파일에 나오는 낯선 말]
// - GET 은 조회, POST 는 입력을 보내 처리 요청, PUT 은 상태 변경에 써요. @ 로 시작하는 표시로 해당 코드를 찾아요.
// - {id} 는 주소 속의 번호예요. schedules 뒤면 일정 번호, inbox 뒤면 받은 초대 번호예요.
// - JSON 은 {"memberIds":[2,3]}처럼 이름과 값을 묶어 보내는 글자 형식이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// collab 은 팀원과 일정을 맞추는 코드가 들어 있는 묶음이에요.
package com.planner.calendar.collab;

// List 는 순서 있는 목록, HttpServletRequest 는 손님이 보낸 요청, ResponseEntity 는 응답을 담아요.
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.DateTexts;
import com.planner.common.RuleException;
import jakarta.servlet.http.HttpServletRequest;

// @RestController 는 이 클래스를 요청 창구로 등록해요. 아래 공통 주소 뒤에 메서드마다 적은 주소를 붙여요.
@RestController
@RequestMapping("/api/calendar/collab")
public class CollabController {
    // 스프링이 생성자에 넣어 준 주방 담당자를 보관해요. 왼쪽 this.service 가 이 클래스의 보관 칸이에요.
    private final CollabService service;
    public CollabController(CollabService service) { this.service=service; }

    // record 는 여러 값을 한 상자에 담는 문법이에요. Selection 은 고른 회원 번호 목록과 날짜예요.
    record Selection(List<Long> memberIds,String date) {}
    // Boolean 은 참(true), 거짓(false)에 더해 아예 값을 보내지 않은 경우(null)도 구분할 수 있어요.
    record Away(Boolean enabled) {}
    // Reply 안에는 참석, 거절, 미정 중 하나를 뜻하는 글자가 들어와요.
    record Reply(String reply) {}

    // failure 는 주방에서 규칙 위반(RuleException)을 알리면 상태 번호와 설명을 함께 보내요.
    // 예를 들어 다른 팀원을 선택하지 않았으면 400, 찾을 수 없는 일정 번호라면 404예요.
    @ExceptionHandler(RuleException.class)
    ResponseEntity<MessageResponse> failure(RuleException e) {
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }

    // members 는 /api/calendar/collab/members 로 들어오는 조회예요. @RequestParam 은 주소 뒤 ?after=20 같은 값을 읽어요.
    @GetMapping("/members")
    List<CollabService.Member> members(HttpServletRequest r,@RequestParam(defaultValue="0") long after) {
        // r 에서 내 회원 번호를 꺼내요. after 가 없으면 0부터, 20이면 20보다 큰 번호의 팀원을 찾아요.
        return service.members(LoginSession.getUserId(r),after);
    }

    // inbox 는 받은 초대를 최신 번호부터 보여 줘요. before 보다 작은 번호를 찾아서 다음 장을 이어 볼 수 있어요.
    // 처음엔 long(큰 정수)에 담을 수 있는 가장 큰 값을 기준으로 써요.
    @GetMapping("/inbox")
    List<CollabService.Received> inbox(HttpServletRequest r,@RequestParam(defaultValue="9223372036854775807") long before) {
        return service.inbox(LoginSession.getUserId(r),before);
    }

    // owner 는 내가 고른 일정의 부재중 표시와 보낸 초대 목록을 읽어요. @PathVariable 은 주소의 {id}를 숫자로 꺼내요.
    @GetMapping("/schedules/{id}")
    CollabService.OwnerView owner(HttpServletRequest r,@PathVariable long id) {
        return service.owner(LoginSession.getUserId(r),id);
    }

    // away 는 {"enabled":true}처럼 보낸 내용을 @RequestBody 로 읽고 부재중 표시를 켜거나 꺼요.
    // void 는 성공했을 때 따로 돌려줄 값이 없다는 뜻이에요.
    @PutMapping("/schedules/{id}/away")
    void away(HttpServletRequest r,@PathVariable long id,@RequestBody Away input) {
        // 표시를 끄겠다는 false 와 선택하지 않은 null 을 구분해요. 값이 없으면 throw 로 바로 문제를 알려요.
        if(input==null || input.enabled()==null) throw CollabService.bad("부재중 여부를 선택해 주세요.");
        service.away(LoginSession.getUserId(r),id,input.enabled());
    }

    // invite 는 일정 하나에 선택한 팀원을 초대해요. input == null ? A : B 는 입력이 비었으면 A, 있으면 B 예요.
    // 목록이 없거나 자격이 없는 사람이 포함된 경우는 주방에서 판단해요.
    @PostMapping("/schedules/{id}/invites")
    void invite(HttpServletRequest r,@PathVariable long id,@RequestBody Selection input) {
        service.invite(LoginSession.getUserId(r),id,input==null?null:input.memberIds());
    }

    // reply 는 받은 초대에 답해요. 예를 들어 /inbox/17 에 {"reply":"ACCEPTED"}를 보내면 17번 초대에 참석한다는 뜻이에요.
    @PutMapping("/inbox/{id}")
    void reply(HttpServletRequest r,@PathVariable long id,@RequestBody Reply input) {
        service.reply(LoginSession.getUserId(r),id,input==null?null:input.reply());
    }

    // slots 는 {"memberIds":[2,3],"date":"2026-12-15"}처럼 내용을 받아요. 나와 두 팀원이 모두 빈 30분 단위를 찾아요.
    @PostMapping("/slots")
    List<CollabService.Slot> slots(HttpServletRequest r,@RequestBody Selection input) {
        if(input==null) throw CollabService.bad("조회 조건을 선택해 주세요.");
        // 날짜 글자를 계산 가능한 날짜로 바꿔요. 잘못된 날짜는 주방에서 확인한 뒤 안내해요.
        return service.slots(LoginSession.getUserId(r),input.memberIds(),DateTexts.parseDate(input.date()));
    }

    // check 는 내가 이미 만든 일정의 시간과 다른 일정이 겹치는지 검사해요.
    // 답에는 겹치는지와 부재중 일정도 겹쳤는지만 담고, 다른 사람의 제목이나 사유는 담지 않아요.
    @PostMapping("/schedules/{id}/check")
    CollabService.Check check(HttpServletRequest r,@PathVariable long id,@RequestBody Selection input) {
        return service.check(LoginSession.getUserId(r),id,input==null?null:input.memberIds());
    }
}
