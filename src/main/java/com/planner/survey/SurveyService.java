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

    @Transactional
    public User complete(Long userId, Situation situation, UseType useType) {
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
