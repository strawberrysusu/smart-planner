package com.planner.recommend;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

// 서버가 켜질 때 한 번 실행되어, preset_recommend_items 표가 비어 있으면 상황별 기본 추천 항목을 채워 넣는다.
// 표에 이미 줄이 있으면 아무것도 하지 않는다 (PresetLabelSeeder 와 같은 방식).
// 그래서 아래 목록을 고친 뒤 반영하려면 Workbench 에서 preset_recommend_items 표를 비우고 서버를 다시 켜야 한다.
// 이미 추천 화면을 연 회원은 그때 복사한 자기 목록을 그대로 쓴다 (새 목록은 그 뒤에 처음 여는 회원부터 받는다)
@Component
public class PresetRecommendSeeder implements ApplicationRunner {

    private final PresetRecommendItemRepository presetRecommendItemRepository;

    public PresetRecommendSeeder(PresetRecommendItemRepository presetRecommendItemRepository) {
        this.presetRecommendItemRepository = presetRecommendItemRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (presetRecommendItemRepository.count() > 0) {
            return;
        }

        List<PresetRecommendItem> rows = new ArrayList<>();

        // 교대 근무: 근무 앞뒤에 먹기 부담 없는 식사(나이트 근무 포함)와 쉬는 날 할 일
        add(rows, "SHIFT_WORKER", "근무 전후 식사",
                "나이트 전 든든한 비빔밥", "퇴근 후 따뜻한 야채죽", "계란말이 김밥", "닭가슴살 샐러드", "고구마와 우유",
                "바나나와 그릭요거트", "소고기 미역국 정식", "따뜻한 우동 한 그릇", "두부조림 도시락", "오트밀 한 그릇");
        add(rows, "SHIFT_WORKER", "쉬는 날 할 일",
                "암막 커튼 치고 푹 자기", "낮에 30분 걸으며 햇볕 쬐기", "다음 근무표 확인하기", "일주일 치 장보기",
                "밀린 빨래 돌리기", "20분 스트레칭", "친구와 점심 약속 잡기", "보고 싶던 영화 한 편 보기",
                "병원·은행 볼일 몰아서 보기", "아무것도 안 하고 쉬기");

        // 대학생: 학교 앞에서 먹을 것과 공강 시간에 할 일
        add(rows, "STUDENT", "오늘 뭐 먹지",
                "학식 오늘의 메뉴", "김치찌개", "제육덮밥", "마라탕", "떡볶이와 순대", "돈가스", "쌀국수", "편의점 도시락",
                "햄버거 세트", "비빔밥");
        add(rows, "STUDENT", "공강 시간 할 일",
                "도서관에서 과제 30분", "오늘 들은 수업 복습하기", "시험 범위 정리하기", "팀플 단톡방 확인하기",
                "장학금 공지 확인하기", "캠퍼스 한 바퀴 산책", "학교 헬스장 가기", "다음 학기 수강 계획 세우기",
                "카페에서 책 읽기", "알바 시간표 정리하기");

        // 직장인: 점심 메뉴와 퇴근 후 할 일
        add(rows, "OFFICE_WORKER", "점심 메뉴",
                "김치찌개 백반", "순두부찌개", "칼국수", "돈가스", "쌀국수", "제육볶음", "초밥", "샐러드 도시락", "부대찌개",
                "짬뽕");
        add(rows, "OFFICE_WORKER", "퇴근 후 할 일",
                "헬스장에서 30분 운동", "동네 한 바퀴 산책", "읽던 책 20쪽 읽기", "내일 할 일 세 가지 적기",
                "친구에게 안부 전화하기", "드라마 한 편 보기", "영어 공부 20분", "반신욕 하기", "내일 도시락 싸기",
                "일찍 자기");

        // 취업 준비 중: 저녁 메뉴와 공부·지원 할 일
        add(rows, "JOB_SEEKER", "저녁 메뉴",
                "김치볶음밥", "된장찌개", "닭가슴살 덮밥", "계란 넣은 라면", "참치마요 덮밥", "카레라이스", "순댓국",
                "제육덮밥", "떡볶이", "편의점 김밥과 컵라면");
        add(rows, "JOB_SEEKER", "오늘 할 일",
                "자기소개서 한 문단 고치기", "채용 공고 세 개 찾아보기", "지원한 회사 일정 정리하기",
                "면접 예상 질문 하나 답해 보기", "영어 단어 30개 외우기", "자격증 문제 20개 풀기", "포트폴리오 한 장 다듬기",
                "관심 회사 기사 찾아 읽기", "스터디 과제 하기", "30분 산책으로 머리 식히기");

        presetRecommendItemRepository.saveAll(rows);
    }

    // 한 상황의 한 목록에 항목들을 차례로 더한다.
    // 순서 번호는 그 상황 안에서 이어서 매긴다 (첫 목록 1~10, 둘째 목록 11~20). 그래서 목록 순서도 적은 순서와 같다
    private static void add(List<PresetRecommendItem> rows, String situation, String category, String... titles) {
        int order = 0;
        for (PresetRecommendItem row : rows) {
            if (row.getSituation().equals(situation)) {
                order++;
            }
        }
        for (String title : titles) {
            order++;
            rows.add(new PresetRecommendItem(situation, category, title, order));
        }
    }

}
