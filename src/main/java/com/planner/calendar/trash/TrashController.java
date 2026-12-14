// ====================================================================================
// 이 파일 한눈에 보기: TrashController.java
// ====================================================================================
// [한마디로]
// "일정 휴지통" 창구예요. 식당에서 예약을 취소한 손님이 "취소한 목록을 보고 싶어요" 또는
// "이 예약을 되살려 주세요"라고 하면 직원이 번호표를 확인하고 주방에 넘겨요.
//
// [사이트에서 언제 실행되나요]
// 휴지통을 열거나 다음 장으로 넘길 때 list, 일정 한 건을 복원할 때 restore 가 불려요.
// 처음 일정을 지우는 요청은 일반 달력의 CalendarController 에서 받아요.
//
// [앞뒤로 이어지는 파일]
// TrashPanel.tsx 또는 trashUndo.ts → 이 파일 → TrashService(소유자·보관 기한·개수 검사).
// 성공하면 화면은 목록을 갱신할 수 있고, 실패하면 상태 번호와 이유를 받아요.
//
// [이 파일에 나오는 낯선 말]
// - id 는 일정 번호, revision 은 그 일정이 바뀔 때 올라가는 번호예요. 오래된 창에서 잘못 복원하는 일을 막아요.
// - 요청 주소에서 바뀌는 숫자는 {id}, 주소 뒤 ?로 붙이는 추가 조건은 page 나 revision 이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// package 는 코드가 속한 묶음이에요. trash 에 휴지통 관련 코드를 모았어요.
package com.planner.calendar.trash;

// import 는 필요한 도구를 가져와요. 로그인 번호표를 보는 LoginSession, 응답을 담는 ResponseEntity 등이에요.
import java.time.LocalDate;
import com.planner.auth.CodeMessageResponse;
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.calendar.CalendarRuleException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

// @RestController 는 브라우저의 부탁을 받고 결과를 돌려주는 창구, @RequestMapping 은 공통 주소예요.
@RestController
@RequestMapping("/api/calendar/trash")
public class TrashController {
    // 생성자로 받은 주방 담당자를 trash 에 담아요. this.trash 는 이 객체의 칸, 오른쪽 trash 는 전달받은 값이에요.
    private final TrashService trash;
    public TrashController(TrashService trash) { this.trash = trash; }

    // list 는 GET(조회)을 받아요. /api/calendar/trash?page=1 은 두 번째 장이고 번호가 없으면 0번부터 봐요.
    @GetMapping
    public TrashService.Page list(@RequestParam(defaultValue = "0") int page, HttpServletRequest request) {
        // 요청(request)에 든 로그인 정보로 회원 번호를 알아내요. 내 목록만 보여 주기 위해서예요.
        return trash.list(LoginSession.getUserId(request), page);
    }

    @GetMapping("/latest")
    public TrashService.Page latest(@RequestParam LocalDate date, HttpServletRequest request) {
        return trash.latestOn(LoginSession.getUserId(request), date);
    }

    // restore 는 POST(처리 요청)를 받아요. 예를 들어 /api/calendar/trash/42/restore?revision=1 이라면
    // @PathVariable 로 일정 번호 42를, @RequestParam 으로 화면에서 본 변경 번호 1을 읽어요.
    @PostMapping("/{id}/restore")
    public ResponseEntity<Void> restore(@PathVariable long id, @RequestParam long revision,
            @RequestParam(defaultValue = "false") boolean keepBoth, HttpServletRequest request) {
        // 이 세 값을 보고 서비스에서 복원해요. 서비스가 문제를 알리면 아래 성공 응답까지 진행하지 않아요.
        trash.restore(LoginSession.getUserId(request), id, revision, keepBoth);
        // 204는 성공했으며 본문이 비어 있다는 뜻이에요. <Void> 도 보낼 내용이 없다는 표시예요.
        return ResponseEntity.noContent().build();
    }

    // error 는 달력 규칙 위반 예외를 받아요. 예외는 일을 멈추고 문제를 알리는 신호예요.
    @ExceptionHandler(CalendarRuleException.class)
    public ResponseEntity<?> error(CalendarRuleException e) {
        if (e.getCode() != null) {
            return ResponseEntity.status(e.getStatus()).body(new CodeMessageResponse(e.getMessage(), e.getCode()));
        }
        // 예를 들어 복원하려는 날이 가득 차면 409와 먼저 자리를 비워 달라는 문장을 돌려줘요.
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }
}
