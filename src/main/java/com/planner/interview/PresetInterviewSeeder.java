package com.planner.interview;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

// 서버가 켜질 때 한 번 실행되어, preset_interview_questions 표가 비어 있으면 상황별 기본 면접 질문을 채워 넣는다.
// 표에 이미 줄이 있으면 아무것도 하지 않는다 (PresetLabelSeeder 와 같은 방식).
// 그래서 아래 질문을 고친 뒤 반영하려면 Workbench 에서 preset_interview_questions 표를 비우고 서버를 다시 켜야 한다.
// 이미 면접 연습 화면을 연 회원은 그때 복사한 자기 질문을 그대로 쓴다
@Component
public class PresetInterviewSeeder implements ApplicationRunner {

    private final PresetInterviewQuestionRepository presetInterviewQuestionRepository;

    public PresetInterviewSeeder(PresetInterviewQuestionRepository presetInterviewQuestionRepository) {
        this.presetInterviewQuestionRepository = presetInterviewQuestionRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (presetInterviewQuestionRepository.count() > 0) {
            return;
        }

        List<PresetInterviewQuestion> rows = new ArrayList<>();

        // 교대 근무: 병원, 공장, 경비처럼 교대로 일하는 곳의 면접 (옮길 곳에서 자주 묻는 것)
        add(rows, "SHIFT_WORKER",
                "간단하게 자기소개를 해 주세요.",
                "교대 근무를 하면서 생활 리듬은 어떻게 관리하나요?",
                "야간 근무 중 피곤할 때 집중력을 어떻게 지키나요?",
                "인수인계를 할 때 특히 신경 쓰는 점은 무엇인가요?",
                "근무 중 갑자기 문제가 생겼을 때 대처했던 경험을 말해 주세요.",
                "근무표 때문에 동료와 의견이 달랐던 적이 있나요? 어떻게 풀었나요?",
                "힘든 손님(환자)을 대했던 경험을 말해 주세요.",
                "이곳으로 옮기려는 이유는 무엇인가요?",
                "앞으로 어떤 경력을 쌓고 싶나요?");

        // 대학생: 인턴, 동아리, 장학금 면접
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

        presetInterviewQuestionRepository.saveAll(rows);
    }

    // 한 상황의 질문들을 적은 순서대로 더한다 (순서 번호 1, 2, 3 ...)
    private static void add(List<PresetInterviewQuestion> rows, String situation, String... questions) {
        int order = 0;
        for (String question : questions) {
            order++;
            rows.add(new PresetInterviewQuestion(situation, question, order));
        }
    }

}
