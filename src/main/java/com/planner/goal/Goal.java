// ====================================================================================
// 이 파일 한눈에 보기: Goal.java
// ====================================================================================
// [한마디로]
// 한 회원의 "목표 하나"를 자바로 옮겨 적은 카드예요. 예: "토익 900점", 목표 날짜 2027-03-31.
// 엔티티(Entity)는 창고 장부의 한 줄을 옮겨 적은 카드 같은 거예요. 이 카드 한 장이
// DB 의 goals 표의 한 줄과 짝이에요.
//
// [왜 필요한가요]
// 목표를 DB 에 저장하고 꺼내려면 "목표 한 개는 이런 칸들로 이뤄져 있다"는 설계도가 있어야 해요.
// 이 파일이 없으면 GoalService 와 GoalRepository 가 무엇을 저장하고 꺼낼지 알 수 없어요.
//
// [사이트에서 언제 실행되나요]
// 목표 화면에서 목표를 만들 때(카드가 새로 만들어져 저장돼요), 다 했다고 체크할 때(doneAt 칸이
// 바뀌어요), 목표 목록을 볼 때(저장된 줄이 이 카드로 꺼내져요) 쓰여요.
//
// [앞뒤로 이어지는 파일]
// GoalService 가 이 카드를 만들고 고침 → 이 파일 → GoalRepository 가 DB 와 오가게 해 줘요.
// GoalResponses 의 GoalResponse.from 이 이 카드를 화면에 보낼 모양으로 바꿔요.
//
// [이 파일에 나오는 낯선 말]
// - 엔티티(@Entity): "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - static / final: static 은 객체를 만들지 않고도 쓸 수 있다는 표시, final 은 한 번 정하면
//   바꿀 수 없다는 표시예요.
// - 생성자: 객체를 만들 때 한 번 실행되는 코드예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.goal 폴더(패키지)에 있어요. 목표(goal)에 관한 파일만 모아 둔 곳이에요.
package com.planner.goal;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - LocalDate: 날짜(2027-03-31)를 담는 자바 기본 도구
// - LocalDateTime: 날짜와 시각(2027-03-31 14:30)을 담는 자바 기본 도구
// - jakarta.persistence 아래 것들: 이 클래스를 DB 표와 이어 주는 이름표들(@Entity, @Table 등)
import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// 한 회원의 목표 하나 (goals 표의 한 줄). 예: "토익 900점", 목표 날짜 2027-03-31.
// 날짜는 없어도 된다. 다 했으면 다 한 시각이 적힌다.
// 한 사람의 목표 중에 같은 이름이 두 개 생기지 않게 DB가 막는다
// (MySQL 에서는 대소문자도 같은 것으로 본다)
//
// @Entity: 스프링(정확히는 JPA)이 이 표시를 보면 이 클래스를 DB 표와 이어 줘요.
// 그래서 SQL 을 직접 쓰지 않아도 저장하고 꺼낼 수 있어요.
// @Table(name = "goals", ...): 이어질 표의 이름이 goals 라는 뜻이에요.
// uniqueConstraints: "겹칠 수 없는 조합"을 정하는 곳이에요. 여기서는 user_id(회원 번호)와
// title(목표 이름)의 짝이 같은 줄이 두 개 생기지 않게 DB 가 막아 줘요.
// 같은 사람이 같은 이름의 목표를 만들려 하면 DB 가 거부해요. GoalController 의 create 가
// 그 거부를 받아서 "이미 같은 목표가 있습니다." 로 바꿔 알려요.
@Entity
@Table(name = "goals", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "title" }))
public class Goal {

    // 한 사람이 가질 수 있는 목표 수
    // (문법) public static final int 는 "어디서나 쓸 수 있고, 객체 없이 Goal.MAX_PER_USER 로
    // 부르며, 값을 바꿀 수 없는 정수"예요. GoalService 가 20개를 넘는지 볼 때 이 값을 써요.
    public static final int MAX_PER_USER = 20;

    // 목표 이름 최대 글자 수 (사람이 보는 글자로 센다. Letters 참고)
    public static final int TITLE_MAX = 30;

    // 이 목표의 번호(기본 키). 줄마다 겹치지 않는 번호예요.
    // @Id: "이 칸이 기본 키"라는 표시예요.
    // @GeneratedValue(strategy = GenerationType.IDENTITY): 번호는 우리가 정하지 않고
    // DB 가 저장할 때 알아서 1, 2, 3... 순서로 붙인다는 표시예요.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원의 목표인지
    // @Column(nullable = false): 이 칸은 비워 둘 수 없다는 뜻이에요. 주인 없는 목표가 없게 해요.
    @Column(nullable = false)
    private Long userId;

    // 목표 이름. 글자 수 검사(30자)는 컨트롤러가 하고, 칸은 넉넉히 둔다
    // length = 60: DB 칸이 담을 수 있는 글자 수예요. 검사 한도(30)보다 넉넉하게 잡았어요.
    @Column(nullable = false, length = 60)
    private String title;

    // 목표 날짜. 없어도 된다(null)
    // @Column 표시가 없으면 기본값이라서 비워 둘 수 있어요.
    private LocalDate targetDate;

    // 다 한 시각 (한국 시간). 아직 안 했으면 비어 있다(null)
    private LocalDateTime doneAt;

    // 만든 시각 (한국 시간)
    @Column(nullable = false)
    private LocalDateTime createdAt;

    // 스프링(JPA)이 DB 에서 꺼낸 줄로 카드를 만들 때 쓰는 빈 생성자예요.
    // protected 는 같은 폴더의 파일과 상속받은 클래스만 쓸 수 있다는 표시예요.
    // 우리 코드가 직접 부르지는 않아요. 새 목표는 아래의 생성자로 만들어요.
    protected Goal() {
    }

    // 새 목표 카드를 만드는 생성자예요. GoalService 의 create 가 부르고, 네 값을 받아서
    // 카드의 칸에 넣어요. id 는 DB 가 붙이고, doneAt 은 처음에 비어 있어요(아직 안 했으니까요).
    // (문법) this.userId = userId; 는 "이 카드의 userId 칸에, 받은 userId 값을 넣는다"예요.
    public Goal(Long userId, String title, LocalDate targetDate, LocalDateTime createdAt) {
        this.userId = userId;
        this.title = title;
        this.targetDate = targetDate;
        this.createdAt = createdAt;
    }

    // 아래 getXxx 메서드들은 카드의 칸 값을 밖에서 읽을 수 있게 꺼내 주는 메서드예요.
    // 칸이 private 이라서 이 메서드를 거쳐야 읽을 수 있어요.
    // 번호를 꺼내 줘요.
    public Long getId() {
        return id;
    }

    // 주인 회원 번호를 꺼내 줘요.
    public Long getUserId() {
        return userId;
    }

    // 목표 이름을 꺼내 줘요.
    public String getTitle() {
        return title;
    }

    // 목표 날짜(없으면 null)을 꺼내 줘요.
    public LocalDate getTargetDate() {
        return targetDate;
    }

    // 다 한 시각(안 했으면 null)을 꺼내 줘요.
    public LocalDateTime getDoneAt() {
        return doneAt;
    }

    // 만든 시각을 꺼내 줘요.
    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    // 다 했으면 true
    // doneAt 에 시각이 적혀 있으면(비어 있지 않으면) 다 한 목표예요.
    // (문법) != 는 "같지 않다"예요. doneAt != null 은 "doneAt 이 비어 있지 않다"는 뜻이에요.
    public boolean isDone() {
        return doneAt != null;
    }

    // 다 했다고 적거나(now) 다시 안 한 것으로 돌린다.
    // 이미 다 한 목표를 또 "다 했다"로 보내면 처음 시각을 그대로 둔다
    // [받는 것] done = 다 했는지(true/false), now = 지금 시각
    // 같은 요청이 두 번 와도 결과가 같게 하려는 거예요. 탭 두 개에서 같이 눌러도 괜찮아요.
    public void changeDone(boolean done, LocalDateTime now) {
        if (!done) {
            // "안 했음"으로 바꾸라는 요청이면 다 한 시각을 지워요.
            this.doneAt = null;
        } else if (this.doneAt == null) {
            // "다 했음"인데 아직 시각이 없을 때만 지금 시각을 적어요.
            // 이미 시각이 있으면 아무것도 하지 않아서 처음 시각이 그대로 남아요.
            this.doneAt = now;
        }
    }

}
