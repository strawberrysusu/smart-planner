package com.planner.goal;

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
// 같은 사람의 요청이 동시에 와도 하나씩 차례로 처리되어서 "20개까지", "같은 이름 금지" 검사를 둘 다 통과해 버리는 일이 없다
@Service
public class GoalService {

    static final String SAME_TITLE = "이미 같은 목표가 있습니다.";

    private final GoalRepository goalRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public GoalService(GoalRepository goalRepository, UserRepository userRepository, Clock clock) {
        this.goalRepository = goalRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    // 내 목표 전부 (만든 순서). 읽기만 한다
    public GoalListResponse list(Long userId) {
        List<GoalResponse> goals = new ArrayList<>();
        for (Goal goal : goalRepository.findByUserIdOrderByIdAsc(userId)) {
            goals.add(GoalResponse.from(goal));
        }
        return new GoalListResponse(goals, Goal.MAX_PER_USER, Goal.TITLE_MAX);
    }

    // 목표를 만든다. targetDate 는 없어도 된다(null)
    @Transactional
    public void create(Long userId, String title, LocalDate targetDate) {
        lockUser(userId);
        List<Goal> goals = goalRepository.findByUserIdOrderByIdAsc(userId);
        if (goals.size() >= Goal.MAX_PER_USER) {
            throw new RuleException(HttpStatus.CONFLICT, "목표는 " + Goal.MAX_PER_USER + "개까지 만들 수 있습니다.");
        }
        for (Goal goal : goals) {
            // 대소문자만 다른 이름도 같은 것으로 본다 (MySQL 의 비교 방법과 맞춘다). 다 한 목표와도 겹치면 안 된다
            if (goal.getTitle().equalsIgnoreCase(title)) {
                throw new RuleException(HttpStatus.CONFLICT, SAME_TITLE);
            }
        }
        goalRepository.save(new Goal(userId, title, targetDate, LocalDateTime.now(clock)));
    }

    // 다 했음(true) / 안 했음(false)으로 바꾼다. 남의 목표거나 이미 지워졌으면 404.
    // 같은 값을 두 번 보내도 결과가 같다 (탭 두 개에서 같이 눌러도 괜찮다)
    @Transactional
    public void changeDone(Long userId, Long goalId, boolean done) {
        lockUser(userId);
        findMine(userId, goalId).changeDone(done, LocalDateTime.now(clock));
    }

    // 내 목표를 지운다. 남의 목표거나 이미 지워졌으면 404
    @Transactional
    public void delete(Long userId, Long goalId) {
        lockUser(userId);
        goalRepository.delete(findMine(userId, goalId));
    }

    // 이 번호의 목표가 이 회원의 것이면 돌려준다. 남의 것이거나 없으면 404
    private Goal findMine(Long userId, Long goalId) {
        return goalRepository.findByIdAndUserId(goalId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "목표를 찾을 수 없습니다."));
    }

    // 이 회원 줄을 잠근다. 이 트랜잭션이 끝날 때까지 같은 회원의 다른 바꾸는 요청은 기다린다
    private void lockUser(Long userId) {
        userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}
