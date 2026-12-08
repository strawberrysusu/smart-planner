package com.planner.label;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

// 서버가 켜질 때 한 번 실행되어, preset_labels 표가 비어 있으면 기본 라벨을 채워 넣는다.
// 표에 이미 줄이 있으면 아무것도 하지 않는다.
// 그래서 아래 목록을 고친 뒤 반영하려면 Workbench 에서 preset_labels 표를 비우고 서버를 다시 켜야 한다
@Component
public class PresetLabelSeeder implements ApplicationRunner {

    private final PresetLabelRepository presetLabelRepository;

    public PresetLabelSeeder(PresetLabelRepository presetLabelRepository) {
        this.presetLabelRepository = presetLabelRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (presetLabelRepository.count() > 0) {
            return;
        }

        presetLabelRepository.saveAll(List.of(
                // 교대 근무
                new PresetLabel("SHIFT_WORKER", "데이", "blue", 1),
                new PresetLabel("SHIFT_WORKER", "이브닝", "purple", 2),
                new PresetLabel("SHIFT_WORKER", "나이트", "green", 3),
                new PresetLabel("SHIFT_WORKER", "오프", "orange", 4),
                new PresetLabel("SHIFT_WORKER", "휴가", "teal", 5),
                new PresetLabel("SHIFT_WORKER", "교육", "yellow", 6),
                // 대학생
                new PresetLabel("STUDENT", "수업", "blue", 1),
                new PresetLabel("STUDENT", "과제", "purple", 2),
                new PresetLabel("STUDENT", "시험", "orange", 3),
                new PresetLabel("STUDENT", "알바", "green", 4),
                new PresetLabel("STUDENT", "휴일", "gray", 5),
                // 직장인
                new PresetLabel("OFFICE_WORKER", "출근", "blue", 1),
                new PresetLabel("OFFICE_WORKER", "재택", "teal", 2),
                new PresetLabel("OFFICE_WORKER", "회의", "purple", 3),
                new PresetLabel("OFFICE_WORKER", "출장", "orange", 4),
                new PresetLabel("OFFICE_WORKER", "휴가", "green", 5),
                // 취업 준비 중
                new PresetLabel("JOB_SEEKER", "면접", "blue", 1),
                new PresetLabel("JOB_SEEKER", "서류", "purple", 2),
                new PresetLabel("JOB_SEEKER", "스터디", "green", 3),
                new PresetLabel("JOB_SEEKER", "시험", "orange", 4),
                new PresetLabel("JOB_SEEKER", "휴일", "gray", 5)));
    }

}
