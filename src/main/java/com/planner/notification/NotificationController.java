// ====================================================================================
// 이 파일 한눈에 보기: NotificationController.java
// ====================================================================================
// [한마디로]
// 사이트 위쪽 종 버튼이 보내는 요청을 받는 곳이에요. 컨트롤러(Controller)는 식당의 주문 받는
// 직원 같은 거예요. 손님(브라우저)의 주문서(요청)를 받아서 결과를 내줘요. 이 직원은 두 가지
// 주문을 받아요. "내 알림 보여 주세요"와 "이 알림들은 읽었어요"예요.
//
// [왜 필요한가요]
// 이 직원이 없으면 알림이 장부에 쌓여도 화면이 가져갈 길이 없어서 종 버튼에 아무것도 안 떠요.
//
// [사이트에서 언제 실행되나요]
// - GET /api/notifications : 화면이 1분마다 새 알림을 확인할 때, 그리고 종 버튼을 열 때
// - POST /api/notifications/read : 종 버튼으로 목록을 열면 보여 준 알림을 읽음으로 바꾸려고
//   (화면 쪽 파일은 frontend/src 의 NotificationBell.tsx 예요)
// 두 주소 모두 /api 로 시작해서 문지기가 먼저 로그인했는지 살펴봐요.
//
// [앞뒤로 이어지는 파일]
// 브라우저 → 문지기 → 이 파일 → NotificationRepository(장부에서 꺼내기, 읽음 표시)
// 로그인한 회원 번호는 auth 폴더의 LoginSession 에서, 양식은 NotificationResponses 에서 가져와요.
//
// [이 파일에 나오는 낯선 말]
// - 요청(request) / 응답(response): 브라우저가 서버에 보내는 "이거 해 주세요" / 서버가 돌려주는 답
// - 주소(경로): /api/notifications 처럼 "어디로 보내는 요청인지" 적은 글자예요.
// - GET / POST: GET 은 "보여 주세요", POST 는 "새로 만들거나 처리해 주세요"예요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 400 은 보낸 내용이 잘못됐다는 뜻이에요.
// - JSON: 데이터를 글자로 적는 양식이에요. {"ids":[12,11,9]} 처럼 이름과 값을 짝지어 적어요.
// - 세션(HttpSession): 서버가 "이 번호표를 든 사람은 누구"라고 기억해 두는 보관함이에요.
// - ResponseEntity: 상태 코드와 내용을 함께 담아 돌려주는 응답 상자예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.notification 폴더(패키지)에 있어요. 알림에 관한 파일을 모아 둔 곳이에요.
package com.planner.notification;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock / LocalDateTime: 지금 시각을 재는 자바 기본 도구
// - PageRequest: "처음부터 몇 개만 가져와 주세요"를 담는 값 (목록 개수 제한에 써요)
// - HttpStatus: 200, 400 같은 응답 번호에 이름을 붙여 둔 목록
// - GetMapping, PostMapping, RequestMapping, RequestBody, RestController: 요청을 받는 이름표들
// - LoginSession: 요청에서 로그인한 회원 번호를 꺼내 주는 도구 (auth 폴더)
// - MessageResponse: {"message":"..."} 모양으로 문장 하나를 돌려주는 양식 (auth 폴더)
// - NotificationItem 등: 같은 폴더 NotificationResponses 안에 있는 양식들
// - HttpServletRequest: 브라우저가 보낸 요청 하나를 통째로 담은 것
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.notification.NotificationResponses.NotificationHistoryResponse;
import com.planner.notification.NotificationResponses.NotificationItem;
import com.planner.notification.NotificationResponses.NotificationListResponse;
import com.planner.notification.NotificationResponses.ReadRequest;

import jakarta.servlet.http.HttpServletRequest;

// 종 버튼의 알림 요청을 받는 곳. 로그인한 사람만 들어온다 (문지기가 먼저 확인한다).
// 회원 번호는 세션에서 꺼내고, 그 회원의 알림만 읽고 고친다. 그래서 남의 알림은 볼 수도, 읽음으로 바꿀 수도 없다
//
// @RestController: "이 클래스는 요청을 받아서 JSON 으로 답하는 창구"라는 이름표예요.
// @RequestMapping("/api/notifications"): 이 클래스의 모든 메서드 주소가 /api/notifications 로
// 시작한다는 뜻이에요. 아래 메서드의 주소는 이 뒤에 붙어요.
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    // 목록에 보여 주는 알림 수
    private static final int LIST_SIZE = 30;
    private static final int LIST_MAX = 100;
    // 한 번에 읽음으로 바꿀 수 있는 알림 수 (화면은 목록에 보여 준 것만 보내므로 30개를 넘지 않는다)
    private static final int READ_MAX = 100;

    // 알림 장부 창구예요. 스프링이 생성자로 넣어 줘요.
    private final NotificationRepository notificationRepository;
    // 지금 시각을 재는 시계예요. 읽은 시각을 적을 때 써요.
    private final Clock clock;

    // 스프링이 서버를 켤 때 부르는 생성자예요. 필요한 두 가지를 받아서 위의 칸에 보관해요.
    public NotificationController(NotificationRepository notificationRepository, Clock clock) {
        this.notificationRepository = notificationRepository;
        this.clock = clock;
    }

    // 배경 조회가 보지 않은 알림까지 읽음 처리하지 않도록 실제 표시한 번호만 POST로 받는다.
    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) Integer limit, HttpServletRequest httpRequest) {
        int size = limit == null ? LIST_SIZE : limit;
        if (size < 1 || size > LIST_MAX) {
            return badRequest("알림은 한 번에 1~" + LIST_MAX + "개까지 불러올 수 있어요.");
        }
        return ResponseEntity.ok(listOf(LoginSession.getUserId(httpRequest), size));
    }

    // 오래된 알림 기록은 번호(before) 커서로 읽어 중간에 읽음 처리되어도 다음 쪽이 겹치지 않는다.
    @GetMapping("/history")
    public ResponseEntity<?> history(@RequestParam(required = false) Long before,
            @RequestParam(required = false) Integer limit, HttpServletRequest httpRequest) {
        if (before != null && before <= 0) {
            return badRequest("목록 위치가 올바르지 않아요.");
        }
        int size = limit == null ? LIST_SIZE : limit;
        if (size < 1 || size > LIST_MAX) {
            return badRequest("알림은 한 번에 1~" + LIST_MAX + "개까지 불러올 수 있어요.");
        }
        Long userId = LoginSession.getUserId(httpRequest);
        Long cursor = before == null ? Long.MAX_VALUE : before;
        List<Notification> rows = notificationRepository.findHistory(userId, cursor, PageRequest.of(0, size + 1));
        boolean hasMore = rows.size() > size;
        List<NotificationItem> items = new ArrayList<>();
        for (Notification notification : rows.stream().limit(size).toList()) {
            items.add(NotificationItem.from(notification));
        }
        Long nextBefore = hasMore && !items.isEmpty() ? items.get(items.size() - 1).id() : null;
        return ResponseEntity.ok(new NotificationHistoryResponse(items, hasMore, nextBefore));
    }

    private static ResponseEntity<MessageResponse> badRequest(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new MessageResponse(message));
    }

    // ------------------------------------------------------------------------------
    // read: 알림을 읽음으로 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 화면이 보여 준 알림을 읽음으로 바꾼다 (종 버튼으로 목록을 열면 화면이 부른다). 바뀐 뒤의 목록을 돌려준다.
    // 예: POST /api/notifications/read {"ids":[12,11,9]}
    // [언제 불리나요] 주소가 /api/notifications/read 인 POST 요청이 오면 실행돼요.
    // [받는 것] request = 요청에 실려 온 JSON 을 옮겨 담은 것 (ids = 읽음으로 바꿀 알림 번호들),
    //   httpRequest = 이번 요청 전체
    // [돌려주는 것] 잘 됐을 때 200 과 바뀐 뒤의 목록 / 번호가 없거나 너무 많으면 400 과 안내 문장
    //
    // @PostMapping("/read"): 위 클래스 주소 뒤에 /read 를 붙인 주소의 POST 요청을 맡아요.
    // @RequestBody(required = false): 요청에 실려 온 JSON 을 ReadRequest 로 바꿔서 넣어 달라는 표시예요.
    // required = false 라서 아무것도 안 실려 와도 오류로 끊지 않고 null 로 들어와요(아래에서 직접 확인).
    // ResponseEntity<?> 는 상태 코드와 내용을 함께 담는 응답 상자이고, ? 는 내용의 종류가 경우마다
    // 다르다는 뜻이에요. (400 일 때는 안내 문장, 200 일 때는 목록)
    @PostMapping("/read")
    public ResponseEntity<?> read(@RequestBody(required = false) ReadRequest request,
            HttpServletRequest httpRequest) {
        // 1단계. 보낸 내용을 검사해요(검증). 아래 중 하나라도 맞으면 잘못된 요청이에요.
        // (문법) || 는 "또는"이에요. 왼쪽부터 보다가 하나라도 맞으면 나머지는 보지 않아요.
        // - request == null : 요청에 아무것도 안 실려 왔어요.
        // - ids 가 null 이거나 비어 있어요(isEmpty): 읽음으로 바꿀 번호가 하나도 없어요.
        // - ids 가 READ_MAX(100)개보다 많아요: 한꺼번에 너무 많이 시켰어요.
        // - ids 안에 null 이 섞여 있어요: 번호 자리가 비어 있어요.
        // 앞쪽 조건이 먼저 걸러 주기 때문에 뒤쪽 조건을 볼 때 request 와 ids 는 비어 있지 않아요.
        if (request == null || request.ids() == null || request.ids().isEmpty() || request.ids().size() > READ_MAX
                || request.ids().contains(null)) {
            // 400(보낸 내용이 잘못됐다는 뜻의 응답 번호)과 안내 문장을 돌려줘요.
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new MessageResponse("읽음으로 바꿀 알림을 다시 골라 주세요."));
        }
        // 2단계. 로그인한 회원 번호를 꺼내요.
        Long userId = LoginSession.getUserId(httpRequest);
        // 3단계. 장부에서 이 회원의 알림 중 번호가 ids 에 든 것만 읽은 시각을 지금으로 적어요.
        // 남의 알림 번호가 섞여 있어도 userId 조건 때문에 내 것만 바뀌어요.
        notificationRepository.markRead(userId, request.ids(), LocalDateTime.now(clock));
        return ResponseEntity.ok(listOf(userId, LIST_SIZE));
    }

    private NotificationListResponse listOf(Long userId, int size) {
        List<Notification> rows = notificationRepository.findForBell(userId, PageRequest.of(0, size + 1));
        boolean hasMore = rows.size() > size;
        List<NotificationItem> items = new ArrayList<>();
        for (Notification notification : rows.stream().limit(size).toList()) {
            // 장부 카드를 화면용 양식으로 바꿔서 목록에 넣어요.
            items.add(NotificationItem.from(notification));
        }
        return new NotificationListResponse(notificationRepository.countByUserIdAndReadAtIsNull(userId), items,
                hasMore);
    }

}
