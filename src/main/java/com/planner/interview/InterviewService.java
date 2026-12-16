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

    public InterviewResponse list(Long userId) {
        boolean ready = presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.INTERVIEW);
        List<QuestionResponse> questions = new ArrayList<>();
        for (InterviewQuestion question : questionRepository.findByUserIdOrderByIdAsc(userId)) {
            questions.add(QuestionResponse.from(question));
        }
        return new InterviewResponse(ready, questions, InterviewQuestion.MAX_PER_USER, InterviewQuestion.QUESTION_MAX,
                InterviewQuestion.ANSWER_MAX);
    }

    @Transactional
    public void start(Long userId) {
        User user = lockUser(userId);
        if (user.getSituation() == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "설문을 먼저 마쳐 주세요.");
        }
        if (presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.INTERVIEW)) {
            return;
        }
        if (!questionRepository.existsByUserId(userId)) {
            List<PresetInterviewQuestion> presets = presetRepository.findBySituationOrderBySortOrderAsc(user.getSituation());
            if (presets.isEmpty()) {
                return;
            }
            for (PresetInterviewQuestion preset : presets) {
                questionRepository.save(new InterviewQuestion(userId, preset.getQuestion()));
            }
        }
        presetCopyRepository.save(new PresetCopy(userId, PresetCopy.INTERVIEW, LocalDateTime.now(clock)));
    }

    @Transactional
    public void addQuestion(Long userId, String text) {
        lockUser(userId);
        List<InterviewQuestion> questions = questionRepository.findByUserIdOrderByIdAsc(userId);
        if (questions.size() >= InterviewQuestion.MAX_PER_USER) {
            throw new RuleException(HttpStatus.CONFLICT,
                    "질문은 " + InterviewQuestion.MAX_PER_USER + "개까지 만들 수 있습니다.");
        }
        for (InterviewQuestion question : questions) {
            if (question.getQuestion().equalsIgnoreCase(text)) {
                throw new RuleException(HttpStatus.CONFLICT, SAME_QUESTION);
            }
        }
        questionRepository.save(new InterviewQuestion(userId, text));
    }

    @Transactional
    public void deleteQuestion(Long userId, Long questionId, long revision) {
        lockUser(userId);
        InterviewQuestion question = findMine(userId, questionId);
        if (question.getAnswerRevision() != revision) {
            throw new RuleException(HttpStatus.CONFLICT, ANSWER_CHANGED);
        }
        questionRepository.delete(question);
    }

    @Transactional
    public InterviewQuestion saveAnswer(Long userId, Long questionId, String answer, int revision) {
        lockUser(userId);
        InterviewQuestion question = findMine(userId, questionId);
        if (question.getAnswerRevision() != revision) {
            throw new RuleException(HttpStatus.CONFLICT,
                    "다른 곳에서 이 답을 먼저 고쳤습니다. 최신 답을 불러온 뒤 다시 저장해 주세요.");
        }
        question.saveAnswer(answer);
        return question;
    }

    @Transactional
    public InterviewQuestion practice(Long userId, Long questionId) {
        lockUser(userId);
        InterviewQuestion question = findMine(userId, questionId);
        question.practiced(LocalDate.now(clock));
        return question;
    }

    private InterviewQuestion findMine(Long userId, Long questionId) {
        return questionRepository.findByIdAndUserId(questionId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "질문을 찾을 수 없습니다."));
    }

    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}
