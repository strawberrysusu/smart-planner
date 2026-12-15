package com.planner.label;

import java.util.List;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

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
                new PresetLabel("SHIFT_WORKER", "데이", "blue", 1),
                new PresetLabel("SHIFT_WORKER", "이브닝", "purple", 2),
                new PresetLabel("SHIFT_WORKER", "나이트", "green", 3),
                new PresetLabel("SHIFT_WORKER", "오프", "orange", 4),
                new PresetLabel("SHIFT_WORKER", "휴가", "teal", 5),
                new PresetLabel("SHIFT_WORKER", "교육", "yellow", 6),
                new PresetLabel("STUDENT", "수업", "blue", 1),
                new PresetLabel("STUDENT", "과제", "purple", 2),
                new PresetLabel("STUDENT", "시험", "orange", 3),
                new PresetLabel("STUDENT", "알바", "green", 4),
                new PresetLabel("STUDENT", "휴일", "gray", 5),
                new PresetLabel("OFFICE_WORKER", "출근", "blue", 1),
                new PresetLabel("OFFICE_WORKER", "재택", "teal", 2),
                new PresetLabel("OFFICE_WORKER", "회의", "purple", 3),
                new PresetLabel("OFFICE_WORKER", "출장", "orange", 4),
                new PresetLabel("OFFICE_WORKER", "휴가", "green", 5),
                new PresetLabel("JOB_SEEKER", "면접", "blue", 1),
                new PresetLabel("JOB_SEEKER", "서류", "purple", 2),
                new PresetLabel("JOB_SEEKER", "스터디", "green", 3),
                new PresetLabel("JOB_SEEKER", "시험", "orange", 4),
                new PresetLabel("JOB_SEEKER", "휴일", "gray", 5)));
    }

}
