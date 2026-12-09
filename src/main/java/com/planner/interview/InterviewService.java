package com.planner.interview;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.common.PresetCopy;
import com.planner.common.PresetCopyRepository;
import com.planner.common.RuleException;
import com.planner.interview.InterviewResponses.InterviewResponse;
import com.planner.interview.InterviewResponses.QuestionResponse;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 면접 연습의 실제 일: 내 질문 읽기, 처음 한 번 기본 질문 복사하기, 질문 더하기·지우기, 답 저장하기, 연습 횟수 적기.
// 시간 재기(60초, 90초, 120초)는 화면이 한다. 서버는 연습을 마쳤을 때 횟수와 날짜만 적는다.
//
// 바꾸는 일은 전부 먼저 회원 줄을 잠그고 시작한다 (LabelService 와 같은 방법).
// 같은 사람의 요청이 동시에 와도 하나씩 차례로 처리되어서 "50개까지", "같은 질문 금지", "기본 질문은 한 번만 복사",
// "답은 읽어 간 판이 그대로일 때만 저장" 검사를 둘 다 통과해 버리는 일이 없다
@Service
public class InterviewService {

    static final String SAME_QUESTION = "이미 같은 질문이 있습니다.";
    static final String ANSWER_CHANGED = "다른 곳에서 이 질문의 답이 바뀌었어요. 지우지 않았으니, 새 답을 확인한 뒤 다시 지워 주세요.";

    private final InterviewQuestionRepository questionRepository;
    private final PresetInterviewQuestionRepository presetRepository;
    private final PresetCopyRepository presetCopyRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public InterviewService(InterviewQuestionRepository questionRepository,
            PresetInterviewQuestionRepository presetRepository, PresetCopyRepository presetCopyRepository,
            UserRepository userRepository, Clock clock) {
        this.questionRepository = questionRepository;
        this.presetRepository = presetRepository;
        this.presetCopyRepository = presetCopyRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    // 내 질문 전부 (넣은 순서대로). 읽기만 하고 아무것도 바꾸지 않는다 (GET 에서 부른다)
    public InterviewResponse list(Long userId) {
        boolean ready = presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.INTERVIEW);
        List<QuestionResponse> questions = new ArrayList<>();
        for (InterviewQuestion question : questionRepository.findByUserIdOrderByIdAsc(userId)) {
            questions.add(QuestionResponse.from(question));
        }
        return new InterviewResponse(ready, questions, InterviewQuestion.MAX_PER_USER, InterviewQuestion.QUESTION_MAX,
                InterviewQuestion.ANSWER_MAX);
    }

    // 처음 한 번: 내 상황의 기본 질문을 "내 질문"으로 복사한다.
    // 이미 받았으면 아무것도 하지 않는다. 그래서 몇 번을 불러도 결과가 같다 (탭 두 개가 동시에 불러도 한 번만 복사된다)
    @Transactional
    public void start(Long userId) {
        User user = lockUser(userId);
        if (user.getSituation() == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "설문을 먼저 마쳐 주세요.");
        }
        if (presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.INTERVIEW)) {
            return;
        }
        // 표시는 없는데 질문이 있는 경우(예전 데이터를 손으로 고친 경우 등)는 복사하지 않고 표시만 남긴다
        if (!questionRepository.existsByUserId(userId)) {
            List<PresetInterviewQuestion> presets = presetRepository.findBySituationOrderBySortOrderAsc(user.getSituation());
            // 견본 표가 비어 있어서 복사할 것이 없으면 표시를 남기지 않는다 (견본을 다시 채운 뒤 열면 받을 수 있게)
            if (presets.isEmpty()) {
                return;
            }
            for (PresetInterviewQuestion preset : presets) {
                questionRepository.save(new InterviewQuestion(userId, preset.getQuestion()));
            }
        }
        presetCopyRepository.save(new PresetCopy(userId, PresetCopy.INTERVIEW, LocalDateTime.now(clock)));
    }

    // 질문을 맨 뒤에 더한다
    @Transactional
    public void addQuestion(Long userId, String text) {
        lockUser(userId);
        List<InterviewQuestion> questions = questionRepository.findByUserIdOrderByIdAsc(userId);
        if (questions.size() >= InterviewQuestion.MAX_PER_USER) {
            throw new RuleException(HttpStatus.CONFLICT,
                    "질문은 " + InterviewQuestion.MAX_PER_USER + "개까지 만들 수 있습니다.");
        }
        for (InterviewQuestion question : questions) {
            // 대소문자만 다른 글도 같은 것으로 본다 (MySQL 의 비교 방법과 맞춘다)
            if (question.getQuestion().equalsIgnoreCase(text)) {
                throw new RuleException(HttpStatus.CONFLICT, SAME_QUESTION);
            }
        }
        questionRepository.save(new InterviewQuestion(userId, text));
    }

    // 내 질문을 지운다 (적어 둔 답과 연습 기록도 같이 없어진다). 남의 질문이거나 이미 지워졌으면 404.
    // revision = 화면이 본 답의 판 번호. 그사이 다른 탭에서 답을 저장해서 번호가 달라졌으면, 사람이 보지 못한 새 답까지
    // 지우게 되므로 아무것도 지우지 않고 409 로 답한다 (Codex 3차 7번). 화면은 목록을 다시 받아 새 답을 보여 준다.
    // 회원 줄을 잠근 뒤 비교하므로, 같은 번호로 답 저장과 지우기가 동시에 와도 둘 중 하나만 된다
    @Transactional
    public void deleteQuestion(Long userId, Long questionId, long revision) {
        lockUser(userId);
        InterviewQuestion question = findMine(userId, questionId);
        if (question.getAnswerRevision() != revision) {
            throw new RuleException(HttpStatus.CONFLICT, ANSWER_CHANGED);
        }
        questionRepository.delete(question);
    }

    // 답을 저장한다. revision = 화면이 답을 읽어 갈 때 받은 번호.
    // 그사이 다른 탭(또는 다른 기기)에서 답을 저장해서 번호가 달라졌으면, 그 새 답을 모르고 덮어쓰지 않도록 409 로 거절한다
    @Transactional
    public InterviewQuestion saveAnswer(Long userId, Long questionId, String answer, int revision) {
        lockUser(userId);
        InterviewQuestion question = findMine(userId, questionId);
        if (question.getAnswerRevision() != revision) {
            throw new RuleException(HttpStatus.CONFLICT,
                    "다른 곳에서 이 답을 먼저 고쳤습니다. 최신 답을 불러온 뒤 다시 저장해 주세요.");
        }
        question.saveAnswer(answer);
        // 바뀐 값은 이 메서드가 끝날 때(트랜잭션이 끝날 때) DB 에 저장된다
        return question;
    }

    // 연습을 한 번 마쳤다고 적는다 (횟수 + 1, 마지막 연습 날 = 오늘 한국 날짜)
    @Transactional
    public InterviewQuestion practice(Long userId, Long questionId) {
        lockUser(userId);
        InterviewQuestion question = findMine(userId, questionId);
        question.practiced(LocalDate.now(clock));
        return question;
    }

    // 이 번호의 질문이 이 회원의 것이면 돌려준다. 남의 것이거나 없으면 404
    private InterviewQuestion findMine(Long userId, Long questionId) {
        return questionRepository.findByIdAndUserId(questionId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "질문을 찾을 수 없습니다."));
    }

    // 이 회원 줄을 잠그고 읽는다. 이 트랜잭션이 끝날 때까지 같은 회원의 다른 바꾸는 요청은 기다린다
    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}
