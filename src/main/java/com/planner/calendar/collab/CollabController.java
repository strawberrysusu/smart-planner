package com.planner.calendar.collab;

import java.time.YearMonth;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.DateTexts;
import com.planner.common.RuleException;
import jakarta.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/api/calendar/collab")
public class CollabController {
    private final CollabService service;
    public CollabController(CollabService service) { this.service=service; }

    record Selection(List<Long> memberIds,String date) {}
    record Away(Boolean enabled) {}
    record Reply(String reply,CollabService.Seen seen) {}

    @ExceptionHandler(RuleException.class)
    ResponseEntity<MessageResponse> failure(RuleException e) {
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }

    @GetMapping("/members")
    List<CollabService.Member> members(HttpServletRequest r,@RequestParam(defaultValue="0") long after) {
        return service.members(LoginSession.getUserId(r),after);
    }

    @GetMapping("/inbox")
    List<CollabService.Received> inbox(HttpServletRequest r,@RequestParam(defaultValue="9223372036854775807") long before) {
        return service.inbox(LoginSession.getUserId(r),before);
    }

    @GetMapping("/schedules/{id}")
    CollabService.OwnerView owner(HttpServletRequest r,@PathVariable long id) {
        return service.owner(LoginSession.getUserId(r),id);
    }

    @PutMapping("/schedules/{id}/away")
    void away(HttpServletRequest r,@PathVariable long id,@RequestBody Away input) {
        if(input==null || input.enabled()==null) throw CollabService.bad("부재중 여부를 선택해 주세요.");
        service.away(LoginSession.getUserId(r),id,input.enabled());
    }

    @PostMapping("/schedules/{id}/invites")
    void invite(HttpServletRequest r,@PathVariable long id,@RequestBody Selection input) {
        service.invite(LoginSession.getUserId(r),id,input==null?null:input.memberIds());
    }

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

    @PostMapping("/slots")
    List<CollabService.Slot> slots(HttpServletRequest r,@RequestBody Selection input) {
        if(input==null) throw CollabService.bad("조회 조건을 선택해 주세요.");
        return service.slots(LoginSession.getUserId(r),input.memberIds(),DateTexts.parseDate(input.date()));
    }

    @PostMapping("/schedules/{id}/check")
    CollabService.Check check(HttpServletRequest r,@PathVariable long id,@RequestBody Selection input) {
        return service.check(LoginSession.getUserId(r),id,input==null?null:input.memberIds());
    }
}
