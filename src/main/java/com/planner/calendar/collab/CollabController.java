package com.planner.calendar.collab;

import java.time.YearMonth;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import com.planner.auth.LoginSession;
import com.planner.calendar.DateTexts;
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
    record Reply(String reply,CollabService.Seen seen) {}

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
        service.reply(LoginSession.getUserId(r),id,input==null?null:input.reply(),input==null?null:input.seen());
    }

    @DeleteMapping("/schedules/{id}/invites/{memberId}")
    void cancel(HttpServletRequest r,@PathVariable long id,@PathVariable long memberId) {
        service.cancel(LoginSession.getUserId(r),id,memberId);
    }

    @GetMapping("/meetings")
    List<CollabService.Meeting> meetings(HttpServletRequest r,@RequestParam String month) {
        var parsed=DateTexts.parseDate(month+"-01");
        if(parsed==null) throw CollabService.bad("날짜를 확인해 주세요.");
        return service.meetings(LoginSession.getUserId(r),YearMonth.from(parsed));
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
