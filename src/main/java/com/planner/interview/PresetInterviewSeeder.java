// ====================================================================================
// 이 파일 한눈에 보기: PresetInterviewSeeder.java
// ====================================================================================
// [한마디로]
// 서버가 켜질 때 "기본 면접 질문 메뉴판"이 비어 있으면 한 번 채워 넣는 코드예요.
// 식당으로 치면, 가게 문을 열 때 장부의 기본 세트 메뉴판이 비어 있으면 미리 적어 두는 일이에요.
//
// [왜 필요한가요]
// 이 파일이 없으면 기본 질문 표가 빈 채로 남아요. 그러면 면접 연습 화면을 처음 열어도
// 복사해 올 질문이 없어서 빈 목록만 보여요.
//
// [사이트에서 언제 실행되나요]
// 사이트에서 무엇을 눌러서 실행되는 것이 아니에요. 서버(이 자바 프로그램)가 켜질 때 저절로 한 번 실행돼요.
//
// [앞뒤로 이어지는 파일]
// 스프링(서버가 켜질 때) → 이 파일의 run 메서드 → PresetInterviewQuestionRepository → DB
// 채워진 질문은 나중에 InterviewService 의 start 메서드가 읽어 가요.
//
// [이 파일에 나오는 낯선 말]
// - @Component: "이 클래스의 객체를 스프링이 하나 만들어서 보관해 달라"는 이름표예요.
// - 주입(생성자 주입): 필요한 객체를 우리가 new 로 만들지 않고, 스프링이 생성자에 넣어 주는 것이에요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요.
// - 상황: 설문에서 고르는 내 처지예요. 이 파일에는 SHIFT_WORKER, STUDENT, OFFICE_WORKER,
//   JOB_SEEKER 네 가지가 나와요.
// ====================================================================================

// 이 파일은 com.planner.interview 폴더(패키지)에 있어요. 면접 연습에 쓰는 코드를 모아 둔 곳이에요.
package com.planner.interview;

import java.util.ArrayList;
import java.util.List;

// [가져오기(import)]
// - ApplicationRunner: "서버가 다 켜진 직후에 run 메서드를 한 번 실행해 달라"는 약속(인터페이스)
// - ApplicationArguments: 서버를 켤 때 넘긴 옵션 묶음. 이 파일에서는 쓰지 않아요.
// - Component: "스프링이 이 클래스의 객체를 만들어서 보관해 달라"는 이름표(@Component)
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

// 서버가 켜질 때 한 번 실행되어, preset_interview_questions 표가 비어 있으면 상황별 기본 면접 질문을 채워 넣는다.
// 표에 이미 줄이 있으면 아무것도 하지 않는다 (PresetLabelSeeder 와 같은 방식).
// 그래서 아래 질문을 고친 뒤 반영하려면 Workbench 에서 preset_interview_questions 표를 비우고 서버를 다시 켜야 한다.
// 이미 면접 연습 화면을 연 회원은 그때 복사한 자기 질문을 그대로 쓴다
//
// (문법) implements ApplicationRunner 는 "서버가 켜진 직후 run 메서드를 불러 달라는 약속을 지키겠다"는 뜻이에요.
// 그래서 아래에 run 메서드를 꼭 적어야 해요.
// @Component: 스프링이 서버를 켤 때 이 클래스의 객체를 하나 만들어 보관해요. 이 이름표가 없으면
// 스프링이 이 클래스를 몰라서 run 도 불리지 않고, 기본 질문이 채워지지 않아요.
@Component
public class PresetInterviewSeeder implements ApplicationRunner {

    // 기본 질문 표에 말을 거는 창고 담당이에요.
    // (문법) final 은 한 번 정하면 바꿀 수 없다는 표시예요.
    private final PresetInterviewQuestionRepository presetInterviewQuestionRepository;

    // 스프링이 이 객체를 만들 때 창고 담당을 찾아서 여기에 넣어 줘요. (생성자 주입)
    // 받은 담당을 위의 칸에 넣어 두고, 아래 run 메서드에서 써요.
    public PresetInterviewSeeder(PresetInterviewQuestionRepository presetInterviewQuestionRepository) {
        this.presetInterviewQuestionRepository = presetInterviewQuestionRepository;
    }

    // ------------------------------------------------------------------------------
    // run: 기본 질문 채우기
    // ------------------------------------------------------------------------------
    // [하는 일] 기본 질문 표가 비어 있으면 상황별 질문을 만들어서 한꺼번에 저장해요.
    // [언제 불리나요] 서버가 켜진 직후에 스프링이 한 번 불러요. 우리 코드가 직접 부르지 않아요.
    // [받는 것] 서버를 켤 때 넘긴 옵션 묶음(args). 이 파일에서는 쓰지 않아요.
    // [돌려주는 것] 없어요(void).
    //
    // @Override: 위에서 약속한 ApplicationRunner 의 run 을 우리가 실제로 채워 쓴다는 표시예요.
    @Override
    public void run(ApplicationArguments args) {
        // 표에 줄이 한 개라도 있으면 이미 채워진 거예요. 그러면 아무것도 하지 않고 끝내요.
        // 서버를 켤 때마다 질문이 또 들어가서 중복되는 일을 막아요.
        // (문법) count() 는 표의 줄 수를 세요. return 은 "여기서 메서드를 끝낸다"예요.
        if (presetInterviewQuestionRepository.count() > 0) {
            return;
        }

        // 저장할 질문 카드들을 잠시 모아 둘 목록이에요. 맨 아래에서 한꺼번에 저장해요.
        List<PresetInterviewQuestion> rows = new ArrayList<>();

        // 교대 근무: 병원, 공장, 경비처럼 교대로 일하는 곳의 면접 (옮길 곳에서 자주 묻는 것)
        // 아래 add 는 "이 상황의 질문들을 순서대로 목록에 더해 줘"라는 뜻이에요. (add 메서드는 맨 아래에 있어요)
        add(rows, "SHIFT_WORKER",
                "간단하게 자기소개를 해 주세요.",
                "교대 근무를 하면서 생활 리듬은 어떻게 관리하나요?",
                // 위 두 개 뒤로 이어서 순서대로 번호가 붙어요.
                "야간 근무 중 피곤할 때 집중력을 어떻게 지키나요?",
                "인수인계를 할 때 특히 신경 쓰는 점은 무엇인가요?",
                // 질문 글 한 줄이 질문 하나예요.
                "근무 중 갑자기 문제가 생겼을 때 대처했던 경험을 말해 주세요.",
                "근무표 때문에 동료와 의견이 달랐던 적이 있나요? 어떻게 풀었나요?",
                "힘든 손님(환자)을 대했던 경험을 말해 주세요.",
                "이곳으로 옮기려는 이유는 무엇인가요?",
                "앞으로 어떤 경력을 쌓고 싶나요?");

        // 대학생: 인턴, 동아리, 장학금 면접
        // 위와 같은 방식으로 대학생 질문을 더해요.
        add(rows, "STUDENT",
                "간단하게 자기소개를 해 주세요.",
                "지금 전공을 고른 이유는 무엇인가요?",
                "이 활동(인턴, 동아리, 장학금)에 지원한 이유를 말해 주세요.",
                "팀 프로젝트에서 맡았던 역할과 결과를 말해 주세요.",
                "수업 밖에서 스스로 공부하거나 해 본 일이 있나요?",
                "시험과 과제가 겹칠 때 시간을 어떻게 나눠 쓰나요?",
                "가장 기억에 남는 수업과 그 이유는 무엇인가요?",
                "실수했던 경험과 그것을 어떻게 바로잡았는지 말해 주세요.",
                "졸업한 뒤 하고 싶은 일은 무엇인가요?");

        // 직장인: 이직 면접
        // 직장인 질문을 더해요.
        add(rows, "OFFICE_WORKER",
                "지금 하고 있는 일을 1분 안에 소개해 주세요.",
                "이직을 결심한 이유는 무엇인가요?",
                "지금 회사에서 거둔 가장 큰 성과는 무엇인가요?",
                "동료나 상사와 의견이 달랐던 경험과 해결 방법을 말해 주세요.",
                "일이 한꺼번에 몰릴 때 우선순위를 어떻게 정하나요?",
                "잘 풀리지 않았던 프로젝트에서 배운 점을 말해 주세요.",
                "우리 회사에서 해 보고 싶은 일은 무엇인가요?",
                "원하는 처우와 그 이유를 말해 주세요.",
                "3년 뒤에는 어떤 일을 하고 있고 싶나요?");

        // 취업 준비 중: 신입 채용 면접에서 많이 나오는 질문
        // 취업 준비 중인 사람의 질문을 더해요. 이 상황만 질문이 10개예요.
        add(rows, "JOB_SEEKER",
                "1분 동안 자기소개를 해 주세요.",
                "우리 회사에 지원한 이유는 무엇인가요?",
                "이 직무를 고른 이유와 준비해 온 과정을 말해 주세요.",
                "본인의 강점과 약점을 하나씩 말해 주세요.",
                "팀으로 일하다 의견이 부딪쳤던 경험과 해결한 방법을 말해 주세요.",
                "가장 힘들었던 경험과 그것을 어떻게 이겨 냈는지 말해 주세요.",
                "실패했던 경험에서 무엇을 배웠나요?",
                "입사하고 5년 뒤에는 어떤 모습이고 싶나요?",
                "최근에 관심 있게 본 우리 업계 소식이 있나요?",
                "마지막으로 하고 싶은 말이 있나요?");

        // 모아 둔 카드 전부를 DB 에 한 번에 저장해요. 번호(id)는 이때 DB 가 붙여 줘요.
        presetInterviewQuestionRepository.saveAll(rows);
    }

    // 한 상황의 질문들을 적은 순서대로 더한다 (순서 번호 1, 2, 3 ...)
    //
    // [받는 것] rows = 카드를 모아 둘 목록, situation = 상황 이름, questions = 질문 글들
    // (문법) String... questions 는 "글자를 몇 개든 쉼표로 이어서 넘길 수 있다"는 뜻이에요.
    // 안에서는 글자들의 묶음처럼 쓸 수 있어요. static 은 객체를 만들지 않고도 쓸 수 있다는 표시예요.
    private static void add(List<PresetInterviewQuestion> rows, String situation, String... questions) {
        // 순서 번호예요. 0 에서 시작해서 질문 하나마다 1 씩 올라가요.
        int order = 0;
        // (문법) for (A : B) 는 "B 에 든 것을 하나씩 꺼내 A 라고 부르며 반복한다"예요.
        for (String question : questions) {
            // 번호를 먼저 1 올리니까 첫 질문이 1번, 둘째가 2번이 돼요. 작은 숫자가 목록의 앞이에요.
            order++;
            // 상황, 질문 글, 순서 번호로 카드를 만들어 목록에 더해요.
            rows.add(new PresetInterviewQuestion(situation, question, order));
        }
    }

}
