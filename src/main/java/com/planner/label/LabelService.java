package com.planner.label;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.DayLabelRepository;
import com.planner.calendar.DayLabelRepository.LabelDays;
import com.planner.label.LabelSettingResponses.LabelSetting;
import com.planner.user.UserRepository;

// 설정의 "라벨 관리"에서 하는 실제 일: 만들기, 이름·색 바꾸기, 지우기, 순서 바꾸기.
// 바꾸는 일은 전부 먼저 회원 줄을 잠그고 시작한다. 같은 사람이 두 번 빠르게 눌러도 하나씩 차례로 처리되어서
// "20개까지"나 "같은 이름 금지" 검사를 둘 다 통과해 버리는 일이 없다
@Service
public class LabelService {

    private final LabelRepository labelRepository;
    private final DayLabelRepository dayLabelRepository;
    private final UserRepository userRepository;

    public LabelService(LabelRepository labelRepository, DayLabelRepository dayLabelRepository,
            UserRepository userRepository) {
        this.labelRepository = labelRepository;
        this.dayLabelRepository = dayLabelRepository;
        this.userRepository = userRepository;
    }

    // 내 라벨을 순서대로, 날짜 몇 개에 붙어 있는지와 함께
    public List<LabelSetting> list(Long userId) {
        Map<Long, Long> days = new HashMap<>();
        for (LabelDays row : dayLabelRepository.countDaysByLabel(userId)) {
            days.put(row.getLabelId(), row.getDays());
        }
        List<LabelSetting> result = new ArrayList<>();
        for (Label label : labelRepository.findByUserIdOrderBySortOrderAsc(userId)) {
            result.add(new LabelSetting(label.getId(), label.getName(), label.getColor(),
                    days.getOrDefault(label.getId(), 0L)));
        }
        return result;
    }

    // 새 라벨을 맨 뒤에 만든다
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

    // 내 라벨의 이름과 색을 바꾼다. 남의 라벨이면 없는 것처럼 404
    @Transactional
    public void update(Long userId, Long labelId, String name, String color) {
        lockUser(userId);
        Label label = labelRepository.findByIdAndUserId(labelId, userId).orElseThrow(LabelService::notFound);
        if (hasName(labelRepository.findByUserIdOrderBySortOrderAsc(userId), name, labelId)) {
            throw sameName();
        }
        label.change(name, color);
        // 바로 DB에 써 본다. 같은 이름 금지 약속에 걸리면 여기서 알 수 있다
        labelRepository.saveAndFlush(label);
    }

    // 내 라벨을 지운다. 그 라벨을 붙여 둔 날짜들에서도 라벨이 빠진다 (두 일은 함께 되거나 함께 안 된다)
    @Transactional
    public void delete(Long userId, Long labelId) {
        lockUser(userId);
        Label label = labelRepository.findByIdAndUserId(labelId, userId).orElseThrow(LabelService::notFound);
        dayLabelRepository.deleteByUserIdAndLabelId(userId, labelId);
        labelRepository.delete(label);
    }

    // 순서를 바꾼다. ids 는 내 라벨 번호 전부를 원하는 순서대로 담고 있어야 한다
    @Transactional
    public void reorder(Long userId, List<Long> ids) {
        lockUser(userId);
        List<Label> labels = labelRepository.findByUserIdOrderBySortOrderAsc(userId);
        // 빠지거나, 겹치거나, 남의 번호가 섞였으면 다른 창에서 라벨이 바뀐 것으로 보고 거절한다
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

    // 같은 이름(대소문자 무시)의 라벨이 있는지. exceptId 는 비교에서 뺄 라벨 (이름을 고치는 그 라벨 자신)
    static boolean hasName(List<Label> labels, String name, Long exceptId) {
        for (Label label : labels) {
            if (!label.getId().equals(exceptId) && label.getName().equalsIgnoreCase(name)) {
                return true;
            }
        }
        return false;
    }

    // 맨 뒤 순서 번호 + 1
    static int nextSortOrder(List<Label> labels) {
        int max = 0;
        for (Label label : labels) {
            max = Math.max(max, label.getSortOrder());
        }
        return max + 1;
    }

    // 이 회원 줄을 잠근다. 이 트랜잭션이 끝날 때까지 같은 회원의 다른 바꾸는 요청은 기다린다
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
