// ====================================================================================
// 이 파일 한눈에 보기: InterviewService.java
// ====================================================================================
// [한마디로]
// 면접 연습 화면의 실제 일을 처리하는 주방이에요. 내 질문 읽기, 처음 한 번 기본 질문 받기,
// 질문 더하기와 지우기, 답 저장하기, 연습 횟수 적기를 여기서 해요.
//
// [왜 필요한가요]
// 컨트롤러(주문 받는 직원)는 주문서만 받아서 넘겨요. "질문은 50개까지", "같은 질문은 안 됨" 같은
// 규칙은 이 주방에서 지켜요. 이 파일이 없으면 규칙을 지킬 곳이 없어요.
//
// [사이트에서 언제 실행되나요]
// 면접 연습 화면(InterviewPage)을 열면 질문 목록을 받고, 처음이면 기본 질문을 받아 와요.
// 질문을 더하거나 지우거나, 답을 저장하거나, 연습을 마쳤을 때도 이 파일이 일해요.
//
// [앞뒤로 이어지는 파일]
// InterviewController → 이 파일 → InterviewQuestionRepository(내 질문), PresetInterviewQuestionRepository
// (기본 질문), PresetCopyRepository(기본 질문을 받았다는 도장), UserRepository(회원 줄 잠그기)
//
// [이 파일에 나오는 낯선 말]
// - @Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// - 트랜잭션(@Transactional): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부 없던 일이 돼요.
// - 예외(exception): "문제가 생겼다"는 신호예요. throw 로 보내고 try ~ catch 로 받아요.
// - 409: 이미 있는 것과 부딪혔다는 뜻의 응답 번호예요. 404 는 그런 것이 없다는 뜻이에요.
// - 잠그기: 한 회원의 줄을 내가 쓰는 동안 같은 회원의 다른 요청이 끼어들지 못하게 막는 거예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com.planner.interview 폴더(패키지)에 있어요. 면접 연습에 쓰는 코드를 모아 둔 곳이에요.
package com.planner.interview;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - Clock: 지금 시각을 알려 주는 자바 기본 도구. 서버의 시계(한국 시간)를 한 곳에서 쓰게 해 줘요.
// - HttpStatus: 400, 404, 409 같은 응답 번호에 이름을 붙여 둔 목록
// - PresetCopy: "기본 목록을 이미 받았다"는 도장 카드 (common 폴더)
// - RuleException: 규칙을 어겼을 때 던지는 예외. 응답 번호와 안내 문장을 담아요 (common 폴더)
// - InterviewResponse, QuestionResponse: 화면에 돌려줄 값의 양식 (InterviewResponses 파일 안에 있어요)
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
//
// 쉽게 말하면, 탭 두 개에서 같은 사람이 동시에 "질문 더하기"를 눌러도 한 명씩 차례로 처리해서
// 규칙이 깨지지 않게 한다는 뜻이에요.
// @Service: 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어 보관해 둬요.
// 컨트롤러가 이 객체를 가져다 쓰기 때문에, 이 이름표가 없으면 면접 연습 화면이 동작하지 않아요.
@Service
public class InterviewService {

    // 같은 질문을 또 더하려 할 때 화면에 보여 줄 안내 문장이에요..
    // (문법) static final 은 "객체 없이 쓸 수 있고, 한 번 정하면 바꿀 수 없는 값"이에요.
    static final String SAME_QUESTION = "이미 같은 질문이 있습니다.";
    // 지우려는 사이에 다른 곳에서 답이 바뀌었을 때 보여 줄 안내 문장이에요.
    static final String ANSWER_CHANGED = "다른 곳에서 이 질문의 답이 바뀌었어요. 지우지 않았으니, 새 답을 확인한 뒤 다시 지워 주세요.";

    // 내 질문(interview_questions 표)을 꺼내고 넣는 창고 담당
    private final InterviewQuestionRepository questionRepository;
    // 기본 질문(preset_interview_questions 표)을 꺼내는 창고 담당
    private final PresetInterviewQuestionRepository presetRepository;
    // "이 회원은 기본 질문을 이미 받았다"는 도장을 찍고 확인하는 창고 담당
    private final PresetCopyRepository presetCopyRepository;
    // 회원 표를 다루는 창고 담당. 회원 줄을 잠글 때 써요.
    private final UserRepository userRepository;
    // 지금 시각을 알려 주는 시계. 서버의 시계를 이 하나로 맞춰 써요.
    private final Clock clock;

    // 스프링이 이 객체를 만들 때 필요한 담당들을 찾아서 여기에 넣어 줘요. (생성자 주입)
    // 받은 다섯 개를 위의 칸에 그대로 넣어 두고, 아래 메서드들이 가져다 써요.
    public InterviewService(InterviewQuestionRepository questionRepository,
            PresetInterviewQuestionRepository presetRepository, PresetCopyRepository presetCopyRepository,
            UserRepository userRepository, Clock clock) {
        // 받은 담당들을 위의 칸에 하나씩 넣어요.
        this.questionRepository = questionRepository;
        this.presetRepository = presetRepository;
        this.presetCopyRepository = presetCopyRepository;
        // 나머지 둘(회원 담당, 시계)도 같은 방식으로 넣어요.
        this.userRepository = userRepository;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------
    // list: 내 질문 목록
    // ------------------------------------------------------------------------------
    // [하는 일] 내 질문 전부를 넣은 순서대로 모아서, 화면에 돌려줄 한 덩어리로 만들어요.
    // [언제 불리나요] 면접 연습 화면을 열 때, 그리고 질문을 더하거나 지운 뒤 목록을 다시 보여 줄 때
    // [받는 것] userId = 로그인한 회원의 번호
    // [돌려주는 것] 기본 질문을 이미 받았는지(ready), 내 질문들, 질문 수 제한과 글자 수 제한
    //
    // 내 질문 전부 (넣은 순서대로). 읽기만 하고 아무것도 바꾸지 않는다 (GET 에서 부른다)
    // 여기에는 @Transactional 이 없어요. 읽기만 하니까 "중간에 실패하면 되돌릴" 것이 없기 때문이에요.
    public InterviewResponse list(Long userId) {
        // 1단계. 이 회원이 기본 질문을 이미 받았다는 도장이 있는지 봐요.
        // 화면은 이 값이 false 면 "기본 질문 받기"를 따로 요청해요.
        boolean ready = presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.INTERVIEW);
        // 2단계. 내 질문을 DB 에서 번호 순서(넣은 순서)대로 꺼내서, 화면에 줄 양식으로 바꿔 담아요.
        // (문법) new ArrayList<>() 는 비어 있는 목록을 만들어요. List<QuestionResponse> 의 < > 는
        // "이 목록에는 QuestionResponse 만 담는다"는 표시예요.
        // for (A : B) 는 "B 에 든 것을 하나씩 꺼내 A 라고 부르며 반복한다"예요.
        List<QuestionResponse> questions = new ArrayList<>();
        for (InterviewQuestion question : questionRepository.findByUserIdOrderByIdAsc(userId)) {
            questions.add(QuestionResponse.from(question));
        }
        // 3단계. 도장 여부, 질문들, 제한 숫자 셋(질문 수, 질문 글자 수, 답 글자 수)을 한 덩어리로 묶어 돌려줘요.
        // 제한 숫자를 같이 보내는 이유는 화면이 같은 제한을 알고 있어야 글자 수를 미리 보여 줄 수 있어서예요.
        return new InterviewResponse(ready, questions, InterviewQuestion.MAX_PER_USER, InterviewQuestion.QUESTION_MAX,
                InterviewQuestion.ANSWER_MAX);
    }

    // ------------------------------------------------------------------------------
    // start: 기본 질문 받기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 상황에 맞는 기본 질문을 "내 질문"으로 복사하고, 받았다는 도장을 찍어요.
    // [언제 불리나요] 면접 연습 화면이 목록을 받았는데 ready 가 false 일 때(= 처음 열 때) 화면이 불러요.
    // [받는 것] userId = 로그인한 회원의 번호
    // [돌려주는 것] 없어요(void). 설문을 안 했으면 400(보낸 내용이 잘못됐다는 응답 번호)을 보내요.
    // [예로 따라가 보기]
    //   취업 준비 중(JOB_SEEKER)인 회원이 처음 화면을 열었다면
    //   1) 회원 줄을 잠그고, 설문에서 고른 상황이 있는지 확인해요.
    //   2) 도장이 없고 내 질문도 없으니, 기본 질문 10개를 순서대로 내 질문으로 복사해요.
    //   3) 마지막에 "받았다"는 도장을 찍어요. 다음부터는 2)를 건너뛰어서 지워도 다시 살아나지 않아요.
    //
    // 처음 한 번: 내 상황의 기본 질문을 "내 질문"으로 복사한다.
    // 이미 받았으면 아무것도 하지 않는다. 그래서 몇 번을 불러도 결과가 같다 (탭 두 개가 동시에 불러도 한 번만 복사된다)
    //
    // @Transactional: 아래 일을 한 묶음으로 처리해요. 복사하다 중간에 실패하면 복사한 것까지 전부 없던 일이 돼요.
    // 그래서 질문은 복사됐는데 도장은 없는 어정쩡한 상태가 남지 않아요.
    @Transactional
    public void start(Long userId) {
        // 1단계. 회원 줄을 잠그고 읽어요. (lockUser 는 맨 아래에 있어요)
        User user = lockUser(userId);
        // 설문에서 상황을 고르지 않았으면(null = 비어 있음) 어떤 질문을 줄지 몰라요. 그래서 400 으로 돌려보내요.
        // (문법) throw 는 "문제가 생겼다"는 신호를 보내고 여기서 메서드를 끝내요.
        if (user.getSituation() == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "설문을 먼저 마쳐 주세요.");
        }
        // 2단계. 이미 받았다는 도장이 있으면 할 일이 없어요. 그냥 끝내요. (몇 번을 불러도 결과가 같게)
        if (presetCopyRepository.existsByUserIdAndKind(userId, PresetCopy.INTERVIEW)) {
            return;
        }
        // 표시는 없는데 질문이 있는 경우(예전 데이터를 손으로 고친 경우 등)는 복사하지 않고 표시만 남긴다
        // 3단계. 내 질문이 하나도 없을 때만 복사해요. 있는데 또 복사하면 같은 질문이 겹치기 때문이에요.
        if (!questionRepository.existsByUserId(userId)) {
            // 내 상황의 기본 질문을 순서 번호가 작은 것부터 꺼내요.
            List<PresetInterviewQuestion> presets = presetRepository.findBySituationOrderBySortOrderAsc(user.getSituation());
            // 견본 표가 비어 있어서 복사할 것이 없으면 표시를 남기지 않는다 (견본을 다시 채운 뒤 열면 받을 수 있게)
            if (presets.isEmpty()) {
                return;
            }
            // 기본 질문을 하나씩 내 질문으로 저장해요. 질문 글만 복사하고, 이 회원의 번호를 붙여요.
            for (PresetInterviewQuestion preset : presets) {
                questionRepository.save(new InterviewQuestion(userId, preset.getQuestion()));
            }
        }
        // 4단계. "기본 질문을 받았다"는 도장을 지금 시각과 함께 찍어요.
        // 이 도장 덕분에 나중에 질문을 전부 지워도 기본 질문이 다시 생기지 않아요.
        presetCopyRepository.save(new PresetCopy(userId, PresetCopy.INTERVIEW, LocalDateTime.now(clock)));
    }

    // ------------------------------------------------------------------------------
    // addQuestion: 질문 더하기
    // ------------------------------------------------------------------------------
    // [하는 일] 내가 쓴 질문을 목록 맨 뒤에 더해요.
    // [언제 불리나요] 면접 연습 화면에서 새 질문을 적어 더하기를 눌렀을 때
    // [받는 것] userId = 회원 번호, text = 새 질문 글 (글자 수 검사는 컨트롤러가 먼저 해요)
    // [돌려주는 것] 없어요(void). 50개가 넘거나 같은 질문이 있으면 409 로 거절해요.
    //
    // 질문을 맨 뒤에 더한다
    @Transactional
    public void addQuestion(Long userId, String text) {
        // 1단계. 회원 줄을 잠가서, 같은 사람의 다른 요청이 끼어들지 못하게 해요.
        // 돌려받는 값은 쓰지 않아서 변수에 담지 않았어요. 잠그는 것이 목적이에요.
        lockUser(userId);
        // 2단계. 지금 내 질문을 모두 꺼내요. 개수와 중복을 확인하려는 거예요.
        List<InterviewQuestion> questions = questionRepository.findByUserIdOrderByIdAsc(userId);
        // 3단계. 이미 한도(50개)에 닿았으면 더 못 더해요. 409(이미 있는 것과 부딪혔다는 응답 번호)로 거절해요.
        if (questions.size() >= InterviewQuestion.MAX_PER_USER) {
            throw new RuleException(HttpStatus.CONFLICT,
                    "질문은 " + InterviewQuestion.MAX_PER_USER + "개까지 만들 수 있습니다.");
        }
        // 4단계. 같은 글의 질문이 이미 있는지 하나씩 비교해요.
        for (InterviewQuestion question : questions) {
            // 대소문자만 다른 글도 같은 것으로 본다 (MySQL 의 비교 방법과 맞춘다)
            // equalsIgnoreCase 는 영어 대문자와 소문자를 같은 글자로 보고 비교해요. 같으면 409 로 거절해요.
            if (question.getQuestion().equalsIgnoreCase(text)) {
                throw new RuleException(HttpStatus.CONFLICT, SAME_QUESTION);
            }
        }
        // 5단계. 모든 검사를 통과했으니 새 질문을 저장해요. 번호가 가장 크니까 목록 맨 뒤에 놓여요.
        questionRepository.save(new InterviewQuestion(userId, text));
    }

    // ------------------------------------------------------------------------------
    // deleteQuestion: 질문 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 질문 하나를 지워요. 적어 둔 답과 연습 기록도 같이 없어져요.
    // [언제 불리나요] 면접 연습 화면에서 질문의 지우기를 눌렀을 때
    // [받는 것] userId = 회원 번호, questionId = 지울 질문의 번호,
    //   revision = 화면이 본 답의 판 번호(답을 저장할 때마다 1 씩 올라가는 번호)
    // [돌려주는 것] 없어요(void). 남의 질문이거나 없으면 404, 판 번호가 다르면 409 로 거절해요.
    //
    // 내 질문을 지운다 (적어 둔 답과 연습 기록도 같이 없어진다). 남의 질문이거나 이미 지워졌으면 404.
    // revision = 화면이 본 답의 판 번호. 그사이 다른 탭에서 답을 저장해서 번호가 달라졌으면, 사람이 보지 못한 새 답까지
    // 지우게 되므로 아무것도 지우지 않고 409 로 답한다 (Codex 3차 7번). 화면은 목록을 다시 받아 새 답을 보여 준다.
    // 회원 줄을 잠근 뒤 비교하므로, 같은 번호로 답 저장과 지우기가 동시에 와도 둘 중 하나만 된다
    @Transactional
    public void deleteQuestion(Long userId, Long questionId, long revision) {
        // 회원 줄을 먼저 잠가요. 그래야 아래 판 번호 비교와 지우기 사이에 다른 요청이 끼어들지 못해요.
        lockUser(userId);
        // 이 질문이 내 것인지 확인하면서 꺼내요. 남의 것이거나 없으면 여기서 404 가 나가요.
        InterviewQuestion question = findMine(userId, questionId);
        // 화면이 본 판 번호와 지금 DB 의 번호가 다르면, 그사이 답이 바뀐 거예요.
        // 새 답을 못 본 채로 지우면 안 되니까 아무것도 지우지 않고 409 로 알려요.
        if (question.getAnswerRevision() != revision) {
            throw new RuleException(HttpStatus.CONFLICT, ANSWER_CHANGED);
        }
        // 검사를 모두 통과했으니 질문을 지워요.
        questionRepository.delete(question);
    }

    // ------------------------------------------------------------------------------
    // saveAnswer: 답 저장
    // ------------------------------------------------------------------------------
    // [하는 일] 질문 하나에 내가 적은 답을 저장해요.
    // [언제 불리나요] 면접 연습 화면에서 답을 적고 저장을 눌렀을 때
    // [받는 것] userId = 회원 번호, questionId = 질문 번호, answer = 답 글,
    //   revision = 화면이 답을 읽어 갈 때 받아 둔 판 번호
    // [돌려주는 것] 저장된 질문. 남의 질문이면 404, 판 번호가 다르면 409 로 거절해요.
    //
    // 답을 저장한다. revision = 화면이 답을 읽어 갈 때 받은 번호.
    // 그사이 다른 탭(또는 다른 기기)에서 답을 저장해서 번호가 달라졌으면, 그 새 답을 모르고 덮어쓰지 않도록 409 로 거절한다
    @Transactional
    public InterviewQuestion saveAnswer(Long userId, Long questionId, String answer, int revision) {
        // 회원 줄을 잠그고, 내 질문인지 확인하면서 꺼내요. (위의 deleteQuestion 과 같은 순서예요)
        lockUser(userId);
        InterviewQuestion question = findMine(userId, questionId);
        // 판 번호가 다르면 다른 곳에서 먼저 고친 거예요. 그 답을 덮어쓰지 않도록 409 로 거절해요.
        if (question.getAnswerRevision() != revision) {
            throw new RuleException(HttpStatus.CONFLICT,
                    "다른 곳에서 이 답을 먼저 고쳤습니다. 최신 답을 불러온 뒤 다시 저장해 주세요.");
        }
        // 질문 카드에 새 답을 넣어요. (판 번호를 올리는 일은 InterviewQuestion 의 saveAnswer 가 해요)
        question.saveAnswer(answer);
        // 바뀐 값은 이 메서드가 끝날 때(트랜잭션이 끝날 때) DB 에 저장된다
        // 그래서 save 를 따로 부르지 않아도 돼요.
        return question;
    }

    // ------------------------------------------------------------------------------
    // practice: 연습 한 번 마침
    // ------------------------------------------------------------------------------
    // [하는 일] 질문 하나를 연습했다고 적어요. 연습 횟수가 1 늘고, 마지막 연습 날이 오늘로 바뀌어요.
    // [언제 불리나요] 면접 연습 화면에서 시간을 재며 연습을 마쳤을 때 (시간 재기는 화면이 해요)
    // [받는 것] userId = 회원 번호, questionId = 질문 번호
    // [돌려주는 것] 기록이 바뀐 질문. 남의 질문이면 404 로 거절해요.
    //
    // 연습을 한 번 마쳤다고 적는다 (횟수 + 1, 마지막 연습 날 = 오늘 한국 날짜)
    @Transactional
    public InterviewQuestion practice(Long userId, Long questionId) {
        lockUser(userId);
        InterviewQuestion question = findMine(userId, questionId);
        // 오늘 날짜를 시계(clock)에서 받아서 넘겨요. 횟수를 올리는 일은 InterviewQuestion 의 practiced 가 해요.
        // 바뀐 값은 위의 saveAnswer 와 같이 메서드가 끝날 때 DB 에 저장돼요.
        question.practiced(LocalDate.now(clock));
        return question;
    }

    // 이 번호의 질문이 이 회원의 것이면 돌려준다. 남의 것이거나 없으면 404
    //
    // 질문 번호만으로 찾지 않고 회원 번호까지 함께 조건으로 걸어요. 번호를 아무 숫자로 바꿔 보내도
    // 남의 질문은 찾아지지 않게 하려는 거예요.
    // (문법) orElseThrow(...) 는 "찾았으면 그것을 주고, 못 찾았으면 괄호 안의 예외를 보낸다"예요.
    // () -> ... 는 람다(이름 없이 짧게 쓴 메서드)로, 못 찾았을 때만 실행돼요.
    private InterviewQuestion findMine(Long userId, Long questionId) {
        return questionRepository.findByIdAndUserId(questionId, userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "질문을 찾을 수 없습니다."));
    }

    // 이 회원 줄을 잠그고 읽는다. 이 트랜잭션이 끝날 때까지 같은 회원의 다른 바꾸는 요청은 기다린다
    //
    // UserRepository 의 findByIdForUpdate 가 "읽으면서 잠그는" 조회예요. 위의 바꾸는 메서드들이 모두
    // 맨 처음에 이것을 불러요. 회원이 없으면 orElseThrow() 가 예외를 보내요.
    private User lockUser(Long userId) {
        return userRepository.findByIdForUpdate(userId).orElseThrow();
    }

}
