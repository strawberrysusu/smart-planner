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
    // 이미 설문을 마친 회원이면 아무것도 바꾸지 않고 null 을 돌려준다 (컨트롤러가 409 로 답한다).
    // 설문은 처음 한 번만이다. 다른 탭에 남아 있던 설문 화면이 나중에 저장해서 이미 고른 상황을 덮어쓰던 일을 막는다 (독립 리뷰 C5).
    // 상황과 쓰는 방식을 바꾸는 것은 설정 화면에서 한다
    @Transactional
    public User complete(Long userId, Situation situation, UseType useType) {
        // 회원 줄을 잠그고 읽는다. 설문이 두 번 동시에 들어와도 라벨이 두 번 복사되지 않고, 둘째는 "이미 마침"이 된다
        User user = userRepository.findByIdForUpdate(userId).orElseThrow();
        if (user.getSituation() != null && user.getUseType() != null) {
            return null;
        }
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
