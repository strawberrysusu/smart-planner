package com.planner.survey;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.label.PresetLabel;
import com.planner.label.PresetLabelRepository;
import com.planner.user.Situation;
import com.planner.user.UseType;
import com.planner.user.User;
import com.planner.user.UserRepository;

// 설문의 실제 일을 하는 곳
@Service
public class SurveyService {

    private final UserRepository userRepository;
    private final PresetLabelRepository presetLabelRepository;
    private final LabelRepository labelRepository;

    public SurveyService(UserRepository userRepository, PresetLabelRepository presetLabelRepository,
            LabelRepository labelRepository) {
        this.userRepository = userRepository;
        this.presetLabelRepository = presetLabelRepository;
        this.labelRepository = labelRepository;
    }

    // 설문 화면에 보여 줄 상황 목록. 상황마다 기본 라벨이 무엇인지도 같이 담는다
    public List<SurveyOptionsResponse.SituationOption> situationOptions() {
        List<SurveyOptionsResponse.SituationOption> options = new ArrayList<>();
        for (Situation situation : Situation.values()) {
            List<SurveyOptionsResponse.PresetLabelView> labels = new ArrayList<>();
            for (PresetLabel preset : presetLabelRepository.findBySituationOrderBySortOrderAsc(situation.name())) {
                labels.add(new SurveyOptionsResponse.PresetLabelView(preset.getName(), preset.getColor()));
            }
            options.add(new SurveyOptionsResponse.SituationOption(situation.name(), situation.getKoreanName(), labels));
        }
        return options;
    }

    // 설문 결과를 저장한다.
    // 이 회원에게 아직 라벨이 없으면, 고른 상황의 기본 라벨을 "내 라벨"로 복사해 준다.
    // @Transactional: 이 안의 저장은 전부 되거나 전부 안 된다. 중간에 실패하면 앞의 저장도 취소된다
    @Transactional
    public User complete(Long userId, Situation situation, UseType useType) {
        // 회원 줄을 잠그고 읽는다. 설문이 두 번 동시에 들어와도 라벨이 두 번 복사되지 않는다
        User user = userRepository.findByIdForUpdate(userId).orElseThrow();
        user.completeSurvey(situation, useType);
        userRepository.save(user);

        if (!labelRepository.existsByUserId(userId)) {
            for (PresetLabel preset : presetLabelRepository.findBySituationOrderBySortOrderAsc(situation.name())) {
                labelRepository.save(new Label(userId, preset.getName(), preset.getColor(), preset.getSortOrder()));
            }
        }
        return user;
    }

}
