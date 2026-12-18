package com.planner.label;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.DayLabel;
import com.planner.calendar.DayLabelRepository;
import com.planner.calendar.DayLabelRepository.LabelDays;
import com.planner.calendar.ScheduleRepository;
import com.planner.label.LabelSettingResponses.LabelSetting;
import com.planner.spoon.SpoonPolicy;
import com.planner.user.User;
import com.planner.user.UserRepository;

@Service
public class LabelService {

    public static final String DAY_COUNT_CHANGED = "LABEL_DAYS_CHANGED";
    public static final String LABEL_CHANGED = "LABEL_CHANGED";

    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;
    private final UserRepository userRepository;

    public LabelService(LabelRepository labelRepository, DayLabelRepository dayLabelRepository,
            ScheduleRepository scheduleRepository, UserRepository userRepository) {
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.scheduleRepository = scheduleRepository;
        this.userRepository = userRepository;
    }

    private Map<Long, Long> scheduleCounts(Long userId) {
        Map<Long, Long> counts = new HashMap<>();
        for (var row : scheduleRepository.countSchedulesByLabel(userId)) {
            counts.put(row.getLabelId(), row.getUses());
        }
        return counts;
    }

    public List<LabelSetting> list(Long userId) {
        Map<Long, Long> schedules = scheduleCounts(userId);
        Map<Long, Long> days = new HashMap<>();
        for (LabelDays row : dayLabelRepository.countDaysByLabel(userId)) {
            days.put(row.getLabelId(), row.getDays());
        }
        int otherReward = userRepository.findById(userId).orElseThrow().getOtherSpoonReward();
        List<LabelSetting> result = new ArrayList<>();
        for (Label label : labelRepository.findByUserIdOrderBySortOrderAsc(userId)) {
            SpoonPolicy.RewardRule rule = SpoonPolicy.ruleOf(label.getName());
            result.add(new LabelSetting(label.getId(), label.getName(), label.getColor(),
                    days.getOrDefault(label.getId(), 0L), schedules.getOrDefault(label.getId(), 0L),
                    isOther(label) ? otherReward : label.getSpoonReward(), rule.min(), rule.max()));
        }
        return result;
    }

    // 이름을 직접 적는 '기타'. 이름이 '기타'인 내 라벨이 있어도 보상은 사용자마다 하나만 둔다
    public LabelSetting other(Long userId) {
        SpoonPolicy.RewardRule rule = SpoonPolicy.ruleOf(SpoonPolicy.OTHER_LABEL);
        return new LabelSetting(DayLabel.CUSTOM_ID, SpoonPolicy.OTHER_LABEL, "gray", 0, 0,
                userRepository.findById(userId).orElseThrow().getOtherSpoonReward(), rule.min(), rule.max());
    }

    private static boolean isOther(Label label) {
        return SpoonPolicy.OTHER_LABEL.equals(label.getName());
    }

    // 라벨의 보상 스푼을 바꾼다. 이미 만든 일정은 만들 때 적어 둔 보상을 그대로 쓴다
    @Transactional
    public void changeSpoonReward(Long userId, Long labelId, Integer reward) {
        User user = userRepository.findByIdForUpdate(userId).orElseThrow();
        Label label = labelId == DayLabel.CUSTOM_ID ? null
                : labelRepository.findByIdAndUserId(labelId, userId).orElseThrow(LabelService::notFound);
        String name = label == null ? SpoonPolicy.OTHER_LABEL : label.getName();
        SpoonPolicy.RewardRule rule = SpoonPolicy.ruleOf(name);
        if (reward == null || !rule.allows(reward)) {
            throw new LabelRuleException(HttpStatus.BAD_REQUEST, "'" + name + "' 보상은 " + rule.min() + "~"
                    + rule.max() + "이슬 사이로 정해 주세요.");
        }
        if (label == null || isOther(label)) {
            user.changeOtherSpoonReward(reward);
        } else {
            label.changeSpoonReward(reward);
        }
    }

    @Transactional
    public void create(Long userId, String name, String color) {
        lockUser(userId);
        List<Label> labels = labelRepository.findByUserIdOrderBySortOrderAsc(userId);
        if (labels.size() >= Label.MAX_PER_USER) {
            throw new LabelRuleException(HttpStatus.CONFLICT, "라벨은 " + Label.MAX_PER_USER + "개까지 만들 수 있습니다.");
        }
        if (hasName(labels, name, null)) {
            throw sameName();
        }
        labelRepository.save(new Label(userId, name, color, nextSortOrder(labels)));
    }

    @Transactional
    public void update(Long userId, Long labelId, String name, String color, String previousName, String previousColor) {
        lockUser(userId);
        Label label = labelRepository.findByIdAndUserId(labelId, userId).orElseThrow(LabelService::notFound);
        if (!label.getName().equals(previousName) || !label.getColor().equals(previousColor)) {
            throw new LabelRuleException(HttpStatus.CONFLICT, "다른 화면에서 이 라벨이 '" + label.getName()
                    + "'(으)로 바뀌었어요. 바꾸지 않았으니, 지금 이름과 색을 보고 다시 저장해 주세요.", LABEL_CHANGED, null);
        }
        if (hasName(labelRepository.findByUserIdOrderBySortOrderAsc(userId), name, labelId)) {
            throw sameName();
        }
        label.change(name, color);
        labelRepository.saveAndFlush(label);
    }

    @Transactional
    public void delete(Long userId, Long labelId, Long shownDays, Long shownSchedules) {
        lockUser(userId);
        Label label = labelRepository.findByIdAndUserId(labelId, userId).orElseThrow(LabelService::notFound);
        if (shownDays != null) {
            long days = dayLabelRepository.countByUserIdAndLabelId(userId, labelId);
            if (days != shownDays) {
                throw new LabelRuleException(HttpStatus.CONFLICT, "그사이 이 라벨을 붙인 날짜가 " + days
                        + "개로 바뀌었어요. 지우지 않았으니, 다시 확인한 뒤 지워 주세요.", DAY_COUNT_CHANGED, days);
            }
        }
        if (shownSchedules != null && !shownSchedules.equals(scheduleCounts(userId).getOrDefault(labelId, 0L))) {
            throw new LabelRuleException(HttpStatus.CONFLICT, "이 라벨을 붙인 일정 수가 바뀌었어요. 다시 확인해 주세요.",
                    DAY_COUNT_CHANGED, shownDays);
        }
        dayLabelRepository.deleteByUserIdAndLabelId(userId, labelId);
        labelRepository.delete(label);
    }

    @Transactional
    public void delete(Long userId, Long labelId, Long shownDays) {
        delete(userId, labelId, shownDays, null);
    }

    @Transactional
    public void delete(Long userId, Long labelId) {
        delete(userId, labelId, null);
    }

    @Transactional
    public void reorder(Long userId, List<Long> ids, List<Long> previousIds) {
        lockUser(userId);
        List<Label> labels = labelRepository.findByUserIdOrderBySortOrderAsc(userId);
        List<Long> nowIds = new ArrayList<>();
        for (Label label : labels) {
            nowIds.add(label.getId());
        }
        if (previousIds == null || !previousIds.equals(nowIds)) {
            throw stale();
        }
        if (ids == null || ids.size() != labels.size() || new HashSet<>(ids).size() != ids.size()) {
            throw stale();
        }
        Map<Long, Label> byId = new HashMap<>();
        for (Label label : labels) {
            byId.put(label.getId(), label);
        }
        for (int i = 0; i < ids.size(); i++) {
            Label label = byId.get(ids.get(i));
            if (label == null) {
                throw stale();
            }
            label.changeSortOrder(i + 1);
        }
    }

    static boolean hasName(List<Label> labels, String name, Long exceptId) {
        for (Label label : labels) {
            if (!label.getId().equals(exceptId) && label.getName().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    static int nextSortOrder(List<Label> labels) {
        int max = 0;
        for (Label label : labels) {
            max = Math.max(max, label.getSortOrder());
        }
        return max + 1;
    }

    private void lockUser(Long userId) {
        userRepository.findByIdForUpdate(userId).orElseThrow();
    }

    private static LabelRuleException notFound() {
        return new LabelRuleException(HttpStatus.NOT_FOUND, "라벨을 찾을 수 없습니다.");
    }

    private static LabelRuleException sameName() {
        return new LabelRuleException(HttpStatus.CONFLICT, "이미 같은 이름의 라벨이 있습니다.");
    }

    private static LabelRuleException stale() {
        return new LabelRuleException(HttpStatus.CONFLICT, "라벨 목록이 바뀌었습니다. 새로고침한 뒤 다시 해 주세요.");
    }

}
