// ====================================================================================
// 이 파일 한눈에 보기: DayLabel.java
// ====================================================================================
// [한마디로]
// "누가, 어느 날짜에, 어떤 색 라벨을 붙였는지"를 적은 장부 한 줄을 자바로 옮겨 적은 카드예요.
// 엔티티(Entity)는 창고 장부의 한 줄을 자바로 옮겨 적은 카드 같은 거예요. 이 카드 한 장이
// DB 의 day_labels 표 한 줄과 짝이에요.
//
// [왜 필요한가요]
// 달력의 날짜마다 색 라벨을 붙이는 기능은 "어느 날에 무슨 라벨이 붙었는지"를 기억해야 해요.
// 이 카드가 없으면 서버를 껐다 켰을 때 날짜별 라벨이 모두 사라져요.
//
// [사이트에서 언제 실행되나요]
// 달력 화면에서 날짜에 라벨을 붙이거나 바꾸거나 떼면 CalendarService 가 이 카드를 만들고 고치고
// 지워요. 달력을 열어서 한 달 치를 볼 때와 팀 달력을 볼 때도 이 카드들을 읽어 와요.
//
// [앞뒤로 이어지는 파일]
// CalendarService, TeamService, LabelService → DayLabelRepository(창고 담당) → 이 카드
//
// [이 파일에 나오는 낯선 말]
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요. day_labels 표에는 날짜별 라벨이 한 줄씩 들어 있어요.
// - @Entity: "이 클래스는 DB 표와 이어진다"는 이름표예요. 객체 하나가 표의 한 줄이에요.
// - @Id, @GeneratedValue: 기본 키라는 표시와, 번호를 DB 가 알아서 붙인다는 표시예요.
// - @Column: 열의 조건을 적는 표시예요. nullable = false 는 "비워 둘 수 없음"이에요.
// - 기본 키(id): 줄마다 하나씩 붙는, 서로 겹치지 않는 번호예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.calendar 폴더(패키지)에 있어요. 달력, 일정, 날짜별 라벨을 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - LocalDate: "2026년 12월 9일" 같은 날짜(시각 없이)를 담는 자바 기본 도구
// - jakarta.persistence 아래의 것들: 이 클래스를 DB 표와 이어 주는 이름표(@Entity, @Table,
//   @Id, @Column 등)와 그 설정에 쓰는 도구들
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

// 아래 줄들은 jakarta.persistence 안의 이름표와 설정 도구예요.
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

// "누가, 어느 날짜에, 어떤 라벨" 을 적은 한 줄 (day_labels 표).
// 한 사람의 한 날짜에는 줄이 하나만 들어간다. 라벨을 여러 개 붙이면 대표 라벨은 labelId 에, 나머지는 extraLabelIds 에 적는다. 같은 (회원, 날짜) 줄이 두 개 생기지 않게 DB가 막는다
//
// @Entity: 스프링(JPA)이 이 표시를 보면 이 클래스를 DB 표의 한 줄로 다뤄요. 이 표시를 떼면
// 저장하고 꺼내는 일이 모두 안 돼요.
// @Table(name = "day_labels", ...): 이 카드가 짝인 표의 이름이 day_labels 라는 뜻이에요.
// uniqueConstraints: "겹칠 수 없는 조합"이에요. user_id(회원 번호)와 label_date(날짜)를 묶은
// 값이 같은 줄을 두 개 만들려고 하면 DB 가 거부해요. 같은 날짜의 줄이 둘 생기는 일을 막아요.
@Entity
@Table(name = "day_labels", uniqueConstraints = @UniqueConstraint(columnNames = { "user_id", "label_date" }))
public class DayLabel {

    // 날짜별 기타는 labels 표의 실제 번호와 분리해요. 설정에서 라벨을 지워도 다른 날짜에 영향이 없어요.
    public static final long CUSTOM_ID = -1L;

    // 줄마다 붙는 번호예요. 직접 정하지 않고 DB 가 저장할 때 알아서 붙여요(IDENTITY).
    // 그래서 새 카드를 만들 때는 비어 있다가, 저장한 뒤에 번호가 채워져요.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 몇 번 회원이 붙였는지예요. 비워 둘 수 없어요.
    @Column(nullable = false)
    private Long userId;

    // 라벨이 붙은 날짜예요. 예: 2026-12-09. 비워 둘 수 없어요.
    @Column(nullable = false)
    private LocalDate labelDate;

    // labels 표의 라벨 번호 또는 날짜별 기타(CUSTOM_ID)
    @Column(nullable = false)
    private Long labelId;

    // 대표 라벨과 함께 붙인 라벨 번호들. "3,5" 처럼 고른 순서대로 적고, 없으면 비워 둬요(null).
    // 라벨은 한 사람이 20개까지라 500칸이면 넉넉해요.
    @Column(length = 500)
    private String extraLabelIds;

    // 기존 날짜 라벨은 세 칸 모두 null이에요. 10개 코드 포인트가 UTF-16에서는 최대 20칸이에요.
    @Column(length = 20)
    private String customName;

    @Column(length = 20)
    private String customColor;

    @Column(length = 36)
    private String customRevision;

    // 기본 생성자예요. 스프링(JPA)이 DB 에서 줄을 꺼내 카드를 만들 때 쓰므로 꼭 있어야 해요.
    // protected 라서 우리 코드는 부를 수 없고, 아래의 값이 있는 생성자로만 새 카드를 만들어요.
    protected DayLabel() {
    }

    // 새 카드를 만드는 생성자예요. CalendarService 가 날짜에 라벨을 처음 붙일 때 불러요.
    // 받은 값 세 개를 각각의 칸에 넣어요. id 는 저장할 때 DB 가 붙여요.
    public DayLabel(Long userId, LocalDate labelDate, Long labelId) {
        this.userId = userId;
        this.labelDate = labelDate;
        this.labelId = labelId;
    }

    // 아래 getId, getUserId, getLabelDate, getLabelId 는 칸의 값을 읽어 가는 메서드예요.
    // 칸이 private 라서 다른 파일은 이 메서드로만 값을 볼 수 있어요.
    // 줄 번호
    public Long getId() {
        return id;
    }

    // 회원 번호
    public Long getUserId() {
        return userId;
    }

    // 라벨이 붙은 날짜
    public LocalDate getLabelDate() {
        return labelDate;
    }

    // 붙은 라벨 번호
    public Long getLabelId() {
        return labelId;
    }

    // 대표 라벨과 함께 붙은 라벨 번호들. 없으면 빈 목록
    public List<Long> getExtraLabelIds() {
        if (extraLabelIds == null || extraLabelIds.isEmpty()) {
            return List.of();
        }
        return Arrays.stream(extraLabelIds.split(",")).map(Long::valueOf).toList();
    }

    void changeExtraLabels(List<Long> ids) {
        extraLabelIds = ids.isEmpty() ? null : ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    // 지워질 라벨을 이 날짜에서 뗀다. 대표 라벨이 지워지면 다음 라벨이 대표가 된다.
    // 남는 라벨이 없으면 그대로 둔다 (줄을 지우는 일은 부르는 쪽이 한다)
    public void dropLabel(Long gone) {
        List<Long> rest = getExtraLabelIds().stream().filter(id -> !id.equals(gone)).toList();
        if (labelId.equals(gone) && !rest.isEmpty()) {
            changeLabel(rest.get(0));
            rest = rest.subList(1, rest.size());
        }
        changeExtraLabels(rest);
    }

    public String getCustomName() {
        return customName;
    }

    public String getCustomColor() {
        return customColor;
    }

    public String getCustomRevision() {
        return customRevision;
    }

    // 일반 라벨로 교체할 때는 이전 개인 정보도 같이 비워요.
    void changeLabel(Long labelId) {
        this.labelId = labelId;
        customName = null;
        customColor = null;
        customRevision = null;
    }

    void changeCustomLabel(String name, String color) {
        labelId = CUSTOM_ID;
        customName = name;
        customColor = color;
        // 삭제 후 같은 내용으로 다시 붙여도 이전 화면의 버전과 겹치지 않아요.
        customRevision = UUID.randomUUID().toString();
    }

}
