// ====================================================================================
// 이 파일 한눈에 보기: GoalService.java
// ====================================================================================
// [한마디로]
// 목표에 관한 실제 규칙을 처리하는 주방이에요. 내 목표 읽기, 만들기, 다 했음 바꾸기, 지우기를
// 맡고, "20개까지", "같은 이름 금지" 같은 규칙을 여기서 지켜요.
//
// [왜 필요한가요]
// 컨트롤러(주문 받는 직원)는 주문서를 받기만 하고, 규칙대로 일을 처리하는 곳이 따로 있어야
// 해요. 이 파일이 없으면 "남의 목표는 못 건드린다" 같은 약속을 지킬 곳이 없어요.
//
// [사이트에서 언제 실행되나요]
// 목표 화면을 열 때(list), 목표를 만들 때(create), 체크 상자를 누를 때(changeDone),
// 지울 때(delete) 실행돼요. 모두 GoalController 가 불러요.
//
// [앞뒤로 이어지는 파일]
// GoalController → 이 파일 → GoalRepository(목표 장부) 와 UserRepository(회원 장부).
// 규칙을 어기면 RuleException(상태 코드와 안내 문장을 담은 신호)을 던져요.
//
// [이 파일에 나오는 낯선 말]
// - 서비스(@Service): "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면
//   전부 없던 일이 돼요.
// - 주입(생성자 주입): 필요한 객체를 우리가 new 로 만들지 않고, 스프링이 생성자에 넣어 주는 것이에요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - 잠금(lock): 한 사람이 일하는 동안 같은 자리를 다른 요청이 못 건드리게 잠시 막는 거예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.goal 폴더(패키지)에 있어요. 목표(goal)에 관한 파일만 모아 둔 곳이에요.
package com.planner.goal;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock: "지금 몇 시인가"를 알려 주는 시계예요. 자바 기본 도구예요.
// - HttpStatus: 200, 404 같은 상태 코드에 이름을 붙여 둔 목록
// - Service, Transactional: 위 낯선 말에 적은 이름표들
// - RuleException: 상태 코드와 안내 문장을 담아 보내는 우리 쪽 예외
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.common.RuleException;
import com.planner.goal.GoalResponses.GoalListResponse;
import com.planner.goal.GoalResponses.GoalResponse;
import com.planner.user.UserRepository;

// 목표의 실제 일: 내 목표 읽기, 만들기, 다 했음·안 했음 바꾸기, 지우기.
// D-day("D-12", "3일 지남")는 화면이 한국 날짜로 계산한다. 서버는 목표 날짜만 지킨다.
//
// 바꾸는 일은 전부 먼저 회원 줄을 잠그고 시작한다 (LabelService 와 같은 방법).
// 같은 사람의 요청이 동시에 와도 하나씩 차례로 처리되어서
// "20개까지", "같은 이름 금지" 검사를 둘 다 통과해 버리는 일이 없다
//
// @Service: 스프링이 이 표시를 보면 서버가 켜질 때 이 클래스의 객체를 하나 만들어 보관해요.
// 그래서 GoalController 의 생성자에 스프링이 이 객체를 넣어 줄 수 있어요.
@Service
public class GoalService {

    // 같은 이름 목표가 있을 때 화면에 보여 줄 안내 문장이에요.
    // 컨트롤러도 같은 문장을 써야 해서 GoalController 가 GoalService.SAME_TITLE 로 가져다 써요.
    // (문법) static final String 은 "객체 없이 쓸 수 있고 바꿀 수 없는 글자"예요.
    static final String SAME_TITLE = "이미 같은 목표가 있습니다.";

    // 필요한 도구 세 가지예요. final 이라 한 번 받으면 바꿀 수 없어요.
    // goalRepository 는 목표 장부, userRepository 는 회원 장부, clock 은 지금 시각을 알려 줘요.
    private final GoalRepository goalRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    // 스프링이 서버를 켤 때 세 도구를 찾아서 이 생성자에 넣어 줘요(생성자 주입).
    // 받은 것을 위의 칸에 그대로 넣어 두고 메서드들이 가져다 써요.
    public GoalService(GoalRepository goalRepository, UserRepository userRepository, Clock clock) {
        this.goalRepository = goalRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------
    // list: 내 목표 전부 읽기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 목표 전부 (만든 순서). 읽기만 한다
    // [언제 불리나요] 목표 화면을 열 때. 만들기, 바꾸기, 지우기가 끝난 뒤에도 컨트롤러가
    //   바뀐 뒤의 목록을 돌려주려고 다시 불러요.
    // [받는 것] userId = 회원 번호
    // [돌려주는 것] 내 목표들, 최대 개수(20), 이름 최대 글자 수(30)를 담은 GoalListResponse
    public GoalListResponse list(Long userId) {
        // 화면에 보낼 목표 양식을 담을 빈 목록을 만들어요.
        // (문법) new ArrayList<>() 는 비어 있는 목록을 새로 만드는 거예요.
        List<GoalResponse> goals = new ArrayList<>();
        // 이 회원의 목표를 번호 순서(만든 순서)대로 꺼내서 하나씩 양식으로 바꿔 담아요.
        // (문법) for (A x : 목록) 은 "목록에서 하나씩 꺼내 x 라고 부르며 안의 줄을 되풀이한다"예요.
        for (Goal goal : goalRepository.findByUserIdOrderByIdAsc(userId)) {
            goals.add(GoalResponse.from(goal));
        }
        return new GoalListResponse(goals, Goal.MAX_PER_USER, Goal.TITLE_MAX);
    }

    // ------------------------------------------------------------------------------
    // create: 목표 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 목표를 만든다. targetDate 는 없어도 된다(null)
    // [언제 불리나요] 목표 화면에서 목표 이름과 날짜를 넣고 만들기를 누르면 컨트롤러가 불러요.
    // [받는 것] userId = 회원 번호, title = 이미 앞뒤 빈칸을 뗀 목표 이름, targetDate = 목표 날짜
    // [돌려주는 것] 없어요(void). 규칙을 어기면 RuleException 이 던져져 409(부딪혔다는 뜻의
    //   상태 코드)와 안내 문장이 컨트롤러에 전해져요.
    //
    // @Transactional: 이 메서드 안의 DB 작업을 한 묶음으로 만들어요. 중간에 예외가 나면
    // 지금까지 한 일이 전부 없던 일이 돼요. 아래 잠금도 이 묶음이 끝날 때 풀려요.
    @Transactional
    public void create(Long userId, String title, LocalDate targetDate) {
        // 1단계. 이 회원 줄을 잠가요. 같은 사람의 다른 요청은 이 일이 끝날 때까지 기다려요.
        lockUser(userId);
        // 2단계. 이 회원이 이미 가진 목표를 전부 꺼내요. 개수와 이름 검사에 둘 다 써요.
        List<Goal> goals = goalRepository.findByUserIdOrderByIdAsc(userId);
        // 3단계. 이미 20개면 더 만들 수 없어요. 409 와 안내 문장을 담아 예외를 던지면
        // 이 메서드는 여기서 끝나요.
        if (goals.size() >= Goal.MAX_PER_USER) {
            throw new RuleException(HttpStatus.CONFLICT, "목표는 " + Goal.MAX_PER_USER + "개까지 만들 수 있습니다.");
        }
        // 4단계. 같은 이름이 있는지 하나씩 비교해요.
        for (Goal goal : goals) {
            // 대소문자만 다른 이름도 같은 것으로 본다 (MySQL 의 비교 방법과 맞춘다).
            // 다 한 목표와도 겹치면 안 된다
            // equalsIgnoreCase 는 영어 대문자와 소문자를 같게 보고 글자를 비교하는 메서드예요.
            if (goal.getTitle().equalsIgnoreCase(title)) {
                throw new RuleException(HttpStatus.CONFLICT, SAME_TITLE);
            }
        }
        // 5단계. 규칙을 모두 통과했으니 새 카드를 만들어 저장해요.
        // LocalDateTime.now(clock) 은 시계가 알려 주는 지금 시각이에요(한국 시간).
        goalRepository.save(new Goal(userId, title, targetDate, LocalDateTime.now(clock)));
    }

    // ------------------------------------------------------------------------------
    // changeDone: 다 했음 / 안 했음 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 다 했음(true) / 안 했음(false)으로 바꾼다. 남의 목표거나 이미 지워졌으면 404.
    //   같은 값을 두 번 보내도 결과가 같다 (탭 두 개에서 같이 눌러도 괜찮다)
    // [언제 불리나요] 목표 화면에서 체크 상자를 누르면 컨트롤러가 불러요.
    // [받는 것] userId = 회원 번호, goalId = 목표 번호, done = 다 했는지
    // [돌려주는 것] 없어요(void). 내 목표가 아니면 404(그런 것이 없다는 상태 코드)예요.
    @Transactional
    public void changeDone(Long userId, Long goalId, boolean done) {
        // 먼저 회원 줄을 잠가요. 그다음 내 목표를 찾아서 카드의 changeDone 으로 바꿔요.
        // 바뀐 카드는 이 묶음이 끝날 때 스프링이 알아서 DB 에 반영해요.
        lockUser(userId);
        findMine(userId, goalId).changeDone(done, LocalDateTime.now(clock));
    }

    // ------------------------------------------------------------------------------
    // delete: 목표 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 목표를 지운다. 남의 목표거나 이미 지워졌으면 404
    // [언제 불리나요] 목표 화면에서 지우기를 누르면 컨트롤러가 불러요.
    // [받는 것] userId = 회원 번호, goalId = 지울 목표 번호
    @Transactional
    public void delete(Long userId, Long goalId) {
        // 잠근 뒤, 내 목표가 맞는지 찾아서 지워요. 없거나 남의 것이면 찾는 단계에서 404 예요.
        lockUser(userId);
        goalRepository.delete(findMine(userId, goalId));
    }

    // 이 번호의 목표가 이 회원의 것이면 돌려준다. 남의 것이거나 없으면 404
    // GoalRepository 의 findByIdAndUserId 는 Optional(있을 수도 없을 수도 있는 상자)을 줘요.
    // (문법) orElseThrow(() -> ...) 는 "상자가 비어 있으면 이 예외를 던진다"예요.
    // () -> 로 시작하는 짧은 식(람다)이 "던질 예외를 만드는 방법"이에요.
    private Goal findMine(Long userId, Long goalId) {
        return goalRepository.findByIdAndUserId(goalId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "목표를 찾을 수 없습니다."));
    }

    // 이 회원 줄을 잠근다. 이 트랜잭션이 끝날 때까지 같은 회원의 다른 바꾸는 요청은 기다린다
    // UserRepository 의 findByIdForUpdate 는 회원 한 줄을 꺼내면서 잠가요.
    // 꺼낸 회원 자체는 쓰지 않고 잠그는 것이 목적이에요. 회원이 없으면 orElseThrow() 가 예외를 던져요.
    private void lockUser(Long userId) {
        userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}
