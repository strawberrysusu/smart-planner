// ====================================================================================
// 이 파일 한눈에 보기: NotificationResponses.java
// ====================================================================================
// [한마디로]
// 알림 화면과 서버가 주고받는 글의 "양식"을 모아 둔 파일이에요. 식당으로 치면 주문서 양식과
// 영수증 양식을 한 서랍에 모아 둔 거예요. 세 가지 양식이 들어 있어요.
// - NotificationListResponse: 종 버튼에 보낼 목록 전체 (안 읽은 수 + 알림들)
// - NotificationItem: 알림 하나
// - ReadRequest: "이 알림들을 읽음으로 바꿔 주세요"라고 화면이 보내는 값
//
// [왜 필요한가요]
// 장부 카드(Notification)를 그대로 보내면 화면이 필요 없는 칸까지 나가고, 시각도 보기 좋은
// 글자가 아니에요. 그래서 화면에 맞는 모양으로 따로 만들어 둬요.
//
// [사이트에서 언제 실행되나요]
// 종 버튼을 열거나 1분마다 새 알림을 확인할 때, 그리고 목록을 열어서 읽음 표시를 보낼 때예요.
//
// [앞뒤로 이어지는 파일]
// NotificationController 가 이 양식을 쓰고, NotificationItem 은 Notification 카드를 받아서 만들어요.
//
// [이 파일에 나오는 낯선 말]
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - JSON: 데이터를 글자로 적는 양식이에요. 이름과 값을 짝지어 적어요.
// - static: 객체를 만들지 않고도 쓸 수 있다는 표시예요. final: 한 번 정하면 바꿀 수 없다는 표시예요.
// - private / public: 이 클래스 안에서만 쓸 수 있음 / 어디서나 쓸 수 있음.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.notification 폴더(패키지)에 있어요. 알림에 관한 파일을 모아 둔 곳이에요.
package com.planner.notification;

// [가져오기(import)]
// - DateTimeFormatter: 시각을 "2026-12-09 13:50" 같은 글자 모양으로 바꾸는 자바 기본 도구
import java.time.format.DateTimeFormatter;
import java.util.List;

// 알림 화면과 주고받는 값의 모양을 모아 둔 곳
//
// 이 클래스는 양식을 담는 서랍일 뿐이라 객체를 만들 일이 없어요. 그래서 final(이 클래스를 물려받아
// 확장하는 것도 막음)로 하고, 아래 생성자를 private 으로 닫아 둬요.
public final class NotificationResponses {

    // 시각을 글자로 바꿀 때 쓰는 틀이에요. yyyy = 연도 네 자리, MM = 달, dd = 날, HH = 시(24시간),
    // mm = 분이에요. 예: 2026-12-09 13:50. static final 이라 하나만 만들어 두고 계속 써요.
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    // 누가 실수로 new NotificationResponses() 를 하지 못하게 막는 빈 생성자예요.
    private NotificationResponses() {
    }

    // 내 알림 목록: 안 읽은 수와 최근 알림들
    // 화면에는 {"unreadCount":3,"items":[...]} 모양의 JSON 글자로 가요.
    // 안 읽은 수(unreadCount)를 목록과 따로 보내는 이유는, 목록에는 30개까지만 담기 때문이에요.
    public record NotificationListResponse(long unreadCount, List<NotificationItem> items) {
    }

    // 알림 하나. createdAt = "2026-12-09 13:50", read = 읽었는지
    public record NotificationItem(Long id, String message, String createdAt, boolean read) {

        // 장부 카드(Notification) 하나를 화면용 양식으로 바꿔요. 아래 컨트롤러가 알림마다 불러요.
        // - 만든 시각은 위의 TIME 틀로 글자로 바꿔요.
        // - 읽은 시각이 비어 있지 않으면(!= null) 읽은 것이라서 read 가 true 가 돼요.
        public static NotificationItem from(Notification notification) {
            return new NotificationItem(notification.getId(), notification.getMessage(),
                    notification.getCreatedAt().format(TIME), notification.getReadAt() != null);
        }
    }

    // 읽음 처리할 때 화면이 보내는 값. ids = 화면이 목록에서 보여 준 안 읽은 알림 번호들
    // 예: {"ids":[12,11,9]}
    public record ReadRequest(List<Long> ids) {
    }

}
