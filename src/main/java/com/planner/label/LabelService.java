// ====================================================================================
// 이 파일 한눈에 보기: LabelService.java
// ====================================================================================
// [한마디로]
// 설정 화면의 "라벨 관리"에서 하는 실제 일을 처리하는 곳이에요.
// 라벨 목록 보여 주기, 새로 만들기, 이름과 색 바꾸기, 지우기, 순서 바꾸기가 여기 있어요.
// 식당으로 치면 주방이에요. 주문 받는 직원(LabelController)이 넘긴 주문서를 받아서,
// 가게의 규칙("라벨은 20개까지", "같은 이름은 안 됨")을 지키면서 실제로 일을 해요.
// 라벨은 달력의 날짜 칸에 붙이는 "데이", "수업" 같은 이름표예요.
//
// [왜 필요한가요]
// 이 파일이 없으면 라벨을 만들거나 고치거나 지울 수 없어요.
// 그리고 규칙을 확인하는 곳이 없어져서 라벨이 21개가 되거나, 같은 이름의 라벨이 두 개 생기거나,
// 남의 라벨을 고치는 일이 생길 수 있어요.
//
// [이 파일이 꼭 지키는 두 가지]
// 1) 바꾸는 일은 전부 먼저 "회원 줄을 잠그고" 시작해요.
//    회원 줄은 users 표에서 그 회원 한 명이 적힌 줄이에요. 잠근다는 것은 "내가 끝낼 때까지
//    이 줄을 잠그려는 다른 요청은 기다리세요"라고 표시하는 거예요.
//    그래서 같은 사람이 버튼을 두 번 빠르게 눌러도 하나씩 차례로 처리돼요.
//    잠그지 않으면 두 요청이 동시에 "지금 19개니까 하나 더 만들어도 돼"라고 판단해서
//    "20개까지"나 "같은 이름 금지" 검사를 둘 다 통과해 버릴 수 있어요.
// 2) 고치기, 지우기, 순서 바꾸기는 화면이 "자기가 본 것"을 같이 보내요.
//    본 것은 이름과 색, 그 라벨이 붙은 날짜 수, 라벨의 순서예요.
//    이 파일은 잠근 뒤에 지금 DB 의 값과 비교해요. 다르면 아무것도 바꾸지 않고
//    409(이미 있는 것과 부딪혔다는 뜻의 응답 번호)로 답해요.
//    설정 화면을 연 뒤에 다른 화면(다른 탭)에서 바뀐 것을 모르고 덮어쓰거나 지우지 않게 하려는 거예요
//    (Codex 3차 9·10번, 독립 리뷰 C1·C4).
//    날짜에 라벨 붙이기(CalendarService)도 같은 회원 줄을 잠가요.
//    그래서 이 파일이 잠그고 있는 동안에는 라벨이 붙은 날짜 수가 바뀌지 않아요.
//
// [사이트에서 언제 실행되나요]
// 메뉴 > 설정 화면의 "라벨 관리" 칸(화면 코드는 LabelSettings.tsx)에서 실행돼요.
// - 설정 화면을 열 때: list 가 돌아요. 라벨 목록과 "날짜 N개"가 보여요.
// - "새 라벨"에 이름과 색을 넣고 "만들기"를 누를 때: create
// - 라벨 옆 "고치기"를 누르고 이름과 색을 바꾼 뒤 "저장"을 누를 때: update
// - 라벨 옆 "지우기"를 누르고 확인 창에서 확인을 누를 때: delete
// - 라벨 옆 위, 아래 화살표를 누를 때: reorder
//
// [앞뒤로 이어지는 파일]
// LabelController (만들기, 고치기, 지우기, 순서 바꾸기 요청을 받는 직원)
// SettingsController (설정 화면을 열 때 list 를 부르는 직원)
//   → LabelService (이 파일, 주방)
//   → LabelRepository (labels 표 담당), DayLabelRepository (day_labels 표 담당),
//     UserRepository (users 표 담당. 여기서는 회원 줄을 잠글 때만 써요)
// 규칙에 어긋나면 LabelRuleException 을 던지고, LabelController 가 그것을 받아서 손님에게 답해요.
//
// [이 파일에 나오는 낯선 말]
// - 서비스(Service): 식당의 주방 같은 곳이에요. 실제 규칙대로 일을 처리해요.
// - 리포지토리(JpaRepository): DB 에서 꺼내고 넣는 일을 맡는 인터페이스예요. 메서드 이름을 규칙대로
//   지으면 스프링이 SQL 을 대신 만들어 줘요.
// - DB(데이터베이스): 데이터를 오래 보관하는 프로그램이에요. 서버를 껐다 켜도 내용이 남아요.
// - 표(table): DB 안의 엑셀 시트 한 장 같은 거예요. `users` 표에는 회원이 한 줄씩 들어 있어요.
// - 트랜잭션(`@Transactional`): 여러 DB 작업을 한 묶음으로 만드는 거예요. 중간에 실패하면 전부
//   없던 일이 돼요.
// - 예외(exception): "문제가 생겼다"는 신호예요. `throw` 로 보내고 `try` ~ `catch` 로 받아요.
// - 상태 코드: 응답 맨 앞에 붙는 세 자리 번호예요. 잘 됐는지 안 됐는지를 번호로 알려 줘요.
//   여기서는 404(그런 것이 없어요)와 409(이미 있는 것과 부딪혀요)가 나와요.
// - Optional: 값이 있을 수도 없을 수도 있는 상자예요.
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - 잠금: DB 의 한 줄에 "내 일이 끝날 때까지 기다리세요"라고 표시해 두는 거예요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 com/planner/label 폴더(패키지)에 속해요.
// 이 폴더는 라벨에 관한 코드(라벨 카드, 창고 담당, 주문 받는 직원, 주방)를 모아 둔 곳이에요.
package com.planner.label;

// [가져오기(import)]
// 다른 곳에 만들어져 있는 도구를 이 파일에서 쓰겠다고 알리는 줄들이에요.
// - ArrayList: 내용을 뒤에 하나씩 덧붙일 수 있는 목록이에요. 자바 기본 도구예요.
// - HashMap: "이름표 → 값"을 짝지어 담는 사전 같은 상자예요. 이름표로 값을 바로 찾을 수 있어요.
// - HashSet: 같은 값을 두 번 담지 못하는 주머니예요. 겹치는 것이 있는지 볼 때 써요.
// - List: 목록이라는 약속(인터페이스)이에요. ArrayList 가 이 약속을 지키는 실제 목록이에요.
// - Map: 사전이라는 약속이에요. HashMap 이 이 약속을 지키는 실제 사전이에요.
// - HttpStatus: 404, 409 같은 응답 번호에 이름을 붙여 둔 목록
// - Service: "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표(@Service)
// - Transactional: 여러 DB 작업을 한 묶음으로 만드는 이름표(@Transactional)
// - DayLabelRepository: day_labels 표(어느 날짜에 어느 라벨이 붙었는지)에서 읽고 쓰는 창고 담당
// - LabelDays: DayLabelRepository 안에 있는 작은 양식이에요. "라벨 번호, 붙은 날짜 수" 한 쌍을 담아요.
// - LabelSetting: 설정 화면에 보낼 라벨 한 개의 양식(번호, 이름, 색, 붙은 날짜 수)
// - UserRepository: users 표(회원)에서 읽고 쓰는 창고 담당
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

// @Service 는 "이 클래스는 실제 규칙을 처리하는 곳"이라는 이름표예요.
// 스프링(프랜차이즈 본사)이 이 이름표를 보면, 프로그램을 켤 때 이 클래스의 객체를 하나 만들어서
// 보관해 둬요. 그리고 이 객체가 필요한 곳(LabelController, SettingsController)에 넣어 줘요.
// 그래서 우리는 어디에서도 new LabelService(...) 라고 직접 쓰지 않아요.
// (문법) public class LabelService 는 "LabelService 라는 설계도를 만든다"는 뜻이에요.
@Service
public class LabelService {

    // 화면이 까닭을 알아보는 짧은 이름 두 개예요. 거절하는 답에 같이 실어 보내요.
    // 사람에게 보여 줄 문장과 따로, 화면 코드가 "왜 거절됐는지"를 정확히 구분하라고 붙이는 이름이에요.
    // 화면 코드(LabelSettings.tsx)에도 똑같은 글자가 적혀 있어서, 한쪽을 바꾸면 다른 쪽도 바꿔야 해요.
    // (문법) public 은 어디서나 쓸 수 있음, static 은 객체를 만들지 않고도 쓸 수 있음,
    //        final 은 한 번 정하면 바꿀 수 없음이라는 표시예요. String 은 글자를 담는 종류예요.
    // DAY_COUNT_CHANGED: 지우려는 라벨이 붙은 날짜 수가 화면이 본 것과 달라요.
    public static final String DAY_COUNT_CHANGED = "LABEL_DAYS_CHANGED";
    // LABEL_CHANGED: 고치려는 라벨의 이름이나 색이 화면이 본 것과 달라요.
    public static final String LABEL_CHANGED = "LABEL_CHANGED";

    // 이 주방이 일할 때 부르는 창고 담당 세 명이에요.
    // (문법) private 은 이 클래스 안에서만 쓸 수 있다는 표시예요.
    //        final 이라서 처음에 한 번 넣으면 다른 것으로 바꿀 수 없어요.
    // labelRepository: labels 표 담당이에요. 라벨을 꺼내고, 새로 적고, 지워요.
    private final LabelRepository labelRepository;
    // dayLabelRepository: day_labels 표 담당이에요. 라벨이 날짜 몇 개에 붙었는지 세고,
    // 라벨을 지울 때 날짜에 붙은 것도 같이 지워요.
    private final DayLabelRepository dayLabelRepository;
    private final ScheduleRepository scheduleRepository;
    // userRepository: users 표 담당이에요. 이 파일에서는 회원 줄을 잠글 때만 써요.
    private final UserRepository userRepository;

    // 생성자예요. 객체를 만들 때 한 번 실행돼요.
    // 우리가 부르지 않고 스프링이 불러요. 스프링이 보관하고 있던 창고 담당 세 명을
    // 괄호 안에 넣어 주고(이것을 "주입"이라고 해요), 우리는 그것을 위의 칸 세 개에 넣어 둬요.
    // (문법) this.labelRepository 는 "이 객체의 칸", 오른쪽의 labelRepository 는 "방금 받은 것"이에요.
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
        // 1단계. "라벨 번호 → 붙은 날짜 수"를 적어 둘 빈 사전을 만들어요.
        // (문법) Map<Long, Long> 의 < > 는 상자에 무엇을 담는지 적는 표시예요.
        //        앞의 Long 은 이름표(라벨 번호), 뒤의 Long 은 값(날짜 수)이에요. Long 은 큰 정수예요.
        Map<Long, Long> days = new HashMap<>();
        // 2단계. 창고 담당에게 "이 회원의 라벨마다 날짜 몇 개에 붙었는지" 한 번에 물어봐요.
        // 답은 (라벨 번호, 날짜 수) 여러 줄이에요. 한 줄씩 꺼내서 사전에 옮겨 적어요.
        // (문법) for (LabelDays row : 목록) 은 "목록에서 하나씩 꺼내 row 라고 부르며 되풀이한다"예요.
        for (LabelDays row : dayLabelRepository.countDaysByLabel(userId)) {
            days.put(row.getLabelId(), row.getDays());
        }
        int otherReward = userRepository.findById(userId).orElseThrow().getOtherSpoonReward();
        // 3단계. 돌려줄 빈 목록을 만들어요.
        List<LabelSetting> result = new ArrayList<>();
        // 4단계. 이 회원의 라벨을 순서 번호가 작은 것부터 꺼내서 하나씩 돌아요.
        for (Label label : labelRepository.findByUserIdOrderBySortOrderAsc(userId)) {
            SpoonPolicy.RewardRule rule = SpoonPolicy.ruleOf(label.getName());
            result.add(new LabelSetting(label.getId(), label.getName(), label.getColor(),
                    days.getOrDefault(label.getId(), 0L), schedules.getOrDefault(label.getId(), 0L),
                    isOther(label) ? otherReward : label.getSpoonReward(), rule.min(), rule.max()));
        }
        // 5단계. 다 채운 목록을 부른 쪽에 돌려줘요.
        return result;
    }

    // 이름이 '기타'인 라벨이 있어도 '기타' 보상은 사용자마다 하나다.
    public LabelSetting other(Long userId) {
        SpoonPolicy.RewardRule rule = SpoonPolicy.ruleOf(SpoonPolicy.OTHER_LABEL);
        return new LabelSetting(DayLabel.CUSTOM_ID, SpoonPolicy.OTHER_LABEL, "gray", 0, 0,
                userRepository.findById(userId).orElseThrow().getOtherSpoonReward(), rule.min(), rule.max());
    }

    private static boolean isOther(Label label) {
        return SpoonPolicy.OTHER_LABEL.equals(label.getName());
    }

    // 이미 만든 일정의 보상은 바뀌지 않는다.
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

    // ------------------------------------------------------------------------------
    // create: 새 라벨 만들기
    // ------------------------------------------------------------------------------
    // [하는 일] 새 라벨을 내 라벨 목록의 맨 뒤에 만들어요.
    // [언제 불리나요] 설정의 "새 라벨"에서 "만들기"를 누르면 LabelController 의 create 가 받아서 불러요.
    // [받는 것] userId = 회원 번호 / name = 라벨 이름 (예: "야근") / color = 색 이름 (예: "blue")
    //   이름이 비었는지, 너무 긴지, 색이 목록에 있는지는 LabelController 가 먼저 확인하고 넘겨요.
    // [돌려주는 것] 없어요(void). 규칙에 어긋나면 LabelRuleException 이라는 예외를 던져요.
    // [예로 따라가 보기]
    //   라벨이 이미 20개인 회원이 "야근"을 만들려고 하면
    //   1) 회원 줄을 잠가요.  2) 라벨을 꺼내 세어 보니 20개예요.
    //   3) 409 와 "라벨은 20개까지 만들 수 있습니다." 문장이 돌아가요. 아무것도 저장되지 않아요.
    // @Transactional 은 이 메서드 안의 DB 작업을 한 묶음으로 만드는 이름표예요.
    // 중간에 예외가 나면 전부 없던 일이 돼요. 그리고 아래에서 건 잠금은 이 묶음이 끝날 때 풀려요.
    @Transactional
    public void create(Long userId, String name, String color) {
        // 1단계. 회원 줄을 잠가요. 같은 회원의 다른 "바꾸는 요청"은 이 메서드가 끝날 때까지 기다려요.
        lockUser(userId);
        // 2단계. 이 회원의 라벨을 순서대로 전부 꺼내요. 잠근 뒤에 꺼내야 믿을 수 있는 최신 목록이에요.
        List<Label> labels = labelRepository.findByUserIdOrderBySortOrderAsc(userId);
        // 3단계. 이미 최대 개수(Label.MAX_PER_USER, 지금은 20)만큼 있으면 만들지 않아요.
        // (문법) >= 는 "크거나 같다"예요. labels.size() 는 목록에 든 개수예요.
        if (labels.size() >= Label.MAX_PER_USER) {
            // (문법) throw 는 "문제가 생겼다"는 신호(예외)를 보내고 이 메서드를 여기서 끝내는 거예요.
            // HttpStatus.CONFLICT 는 409(이미 있는 것과 부딪혔다는 뜻의 응답 번호)예요.
            // 글자와 숫자를 + 로 이으면 한 문장이 돼요.
            throw new LabelRuleException(HttpStatus.CONFLICT, "라벨은 " + Label.MAX_PER_USER + "개까지 만들 수 있습니다.");
        }
        // 4단계. 같은 이름의 라벨이 이미 있으면 만들지 않아요.
        // 세 번째 칸의 null 은 "비교에서 뺄 라벨이 없다"는 뜻이에요. 새로 만드는 것이라 뺄 자신이 없어요.
        if (hasName(labels, name, null)) {
            throw sameName();
        }
        // 5단계. 새 라벨 카드를 만들어서 창고 담당에게 "장부에 적어 주세요"(save) 하고 넘겨요.
        // nextSortOrder(labels) 는 지금 가장 큰 순서 번호에 1 을 더한 값이라, 새 라벨이 맨 뒤에 가요.
        labelRepository.save(new Label(userId, name, color, nextSortOrder(labels)));
    }

    // ------------------------------------------------------------------------------
    // update: 라벨의 이름과 색 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 라벨 하나의 이름과 색을 바꿔요.
    // [언제 불리나요] 설정에서 라벨 옆 "고치기"를 누르고, 이름과 색을 바꾼 뒤 "저장"을 누르면
    //   LabelController 의 update 가 받아서 불러요.
    // [받는 것]
    //   userId = 회원 번호 / labelId = 고칠 라벨의 번호 (예: 3)
    //   name, color = 새 이름과 새 색 (예: "헬스", "teal")
    //   previousName, previousColor = 고치기 칸을 열 때 화면이 본 이름과 색 (예: "운동", "green")
    // [돌려주는 것] 없어요. 안 될 때는 예외를 던져요.
    //   - 그 번호의 라벨이 없거나 남의 라벨이면 404(그런 것이 없다는 뜻의 응답 번호).
    //     남의 라벨도 "없는 것처럼" 답해요. 그 번호의 라벨이 있다는 것조차 알려 주지 않으려는 거예요.
    //   - 화면이 본 이름과 색이 지금과 다르면(다른 화면에서 바꿈) 409
    //   - 새 이름이 내 다른 라벨과 같으면 409
    // [예로 따라가 보기]
    //   탭 두 개로 설정을 열어 두었어요. 첫째 탭에서 "운동"을 "헬스"로 바꿔 저장했어요.
    //   둘째 탭은 아직 "운동"으로 보여요. 둘째 탭에서 "운동"을 "산책"으로 바꿔 저장하면
    //   1) 회원 줄을 잠가요.  2) 라벨을 꺼내 보니 지금 이름은 "헬스"예요.
    //   3) 화면이 본 이름 "운동"과 달라요.
    //   4) 그래서 409 와 "다른 화면에서 이 라벨이 '헬스'(으)로 바뀌었어요..." 문장이 돌아가요.
    //      라벨은 "헬스" 그대로예요.
    @Transactional
    public void update(Long userId, Long labelId, String name, String color, String previousName, String previousColor) {
        // 1단계. 회원 줄을 잠가요.
        lockUser(userId);
        // 2단계. "이 번호이면서 이 회원의 것인 라벨"을 찾아요. 답은 Optional(있을 수도 없을 수도 있는 상자)이에요.
        // orElseThrow(...) 는 "상자에 있으면 꺼내고, 비었으면 괄호 안의 예외를 던져라"예요.
        // (문법) LabelService::notFound 는 "이 클래스의 notFound 메서드를 쓰라"고 가리키는 표시예요.
        //        지금 바로 부르는 것이 아니라, 상자가 비었을 때만 불려요. notFound 는 404 예외를 만들어요.
        Label label = labelRepository.findByIdAndUserId(labelId, userId).orElseThrow(LabelService::notFound);
        // 3단계. 화면이 본 이름과 색이 지금 DB 의 값과 같은지 확인해요.
        // (문법) ! 는 "아니다", || 는 "또는"이에요. 왼쪽이나 오른쪽 중 하나라도 맞으면 전체가 맞아요.
        //        equals 는 글자가 똑같은지 비교해요. 글자는 == 가 아니라 equals 로 비교해야 해요.
        // 풀어 읽으면 "이름이 본 것과 다르다, 또는 색이 본 것과 다르다"예요.
        if (!label.getName().equals(previousName) || !label.getColor().equals(previousColor)) {
            // 다르면 바꾸지 않고 409 로 거절해요. 문장에는 지금 이름을 넣어서 알려 줘요.
            // 세 번째 칸 LABEL_CHANGED 는 화면이 까닭을 알아보는 이름이에요.
            // 네 번째 칸 null 은 "날짜 수는 보낼 것이 없다"는 뜻이에요. 날짜 수는 지우기에서만 써요.
            throw new LabelRuleException(HttpStatus.CONFLICT, "다른 화면에서 이 라벨이 '" + label.getName()
                    + "'(으)로 바뀌었어요. 바꾸지 않았으니, 지금 이름과 색을 보고 다시 저장해 주세요.", LABEL_CHANGED, null);
        }
        // 4단계. 새 이름이 내 다른 라벨과 겹치는지 확인해요. 내 라벨을 전부 꺼내서 hasName 에 넘겨요.
        // 세 번째 칸 labelId 는 "이 라벨 자신은 비교에서 빼라"는 뜻이에요.
        // 빼지 않으면 이름은 그대로 두고 색만 바꿀 때 자기 자신과 겹친다고 거절돼요.
        if (hasName(labelRepository.findByUserIdOrderBySortOrderAsc(userId), name, labelId)) {
            throw sameName();
        }
        // 5단계. 라벨 카드의 이름과 색을 새 값으로 바꿔요. 아직은 자바 안의 카드만 바뀐 상태예요.
        label.change(name, color);
        // 6단계. 바뀐 카드를 지금 바로 DB 에 써 봐요(saveAndFlush 는 "저장하고 곧바로 DB 에 보낸다"예요).
        // DB 에는 "한 사람의 라벨 중에 같은 이름은 안 된다"는 약속이 걸려 있어요.
        // 여기서 바로 써 봐야 그 약속에 걸렸을 때 이 자리에서 알 수 있어요.
        labelRepository.saveAndFlush(label);
    }

    // ------------------------------------------------------------------------------
    // delete (칸 세 개짜리): 라벨 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 라벨을 지워요. 그 라벨을 붙여 둔 날짜들에서도 라벨이 빠져요.
    //   두 일은 한 묶음(@Transactional)이라서 함께 되거나 함께 안 돼요.
    // [언제 불리나요] 설정에서 라벨 옆 "지우기"를 누르고 확인 창에서 확인을 누르면
    //   LabelController 의 delete 가 받아서 불러요.
    // [받는 것]
    //   userId = 회원 번호 / labelId = 지울 라벨의 번호
    //   shownDays = 지우기 전에 화면이 확인 창에 "날짜 N개에서도 라벨이 빠져요"라고 보여 준 그 N (예: 8)
    //   shownDays 가 null 이면 날짜 수를 세지 않고 지워요. null 로 부르는 것은 서버 안의 자동 테스트뿐이에요.
    //   화면에서 온 요청은 LabelController 가 이 숫자를 꼭 받게 해요(없으면 거기서 400 으로 돌려보내요).
    // [돌려주는 것] 없어요. 안 될 때는 예외를 던져요.
    //   - 없는 라벨이거나 남의 라벨이면 404
    //   - 잠근 뒤 다시 센 날짜 수가 shownDays 와 다르면 409 와 지금 숫자.
    //     설정을 연 뒤 다른 화면에서 이 라벨을 더 붙이거나 뗀 경우예요. 화면은 새 숫자로 다시 물어요.
    // [예로 따라가 보기]
    //   확인 창에 "날짜 8개에서도 라벨이 빠져요"라고 나왔는데, 그사이 다른 탭에서 하루 더 붙였다면
    //   1) 회원 줄을 잠가요.  2) 다시 세어 보니 9개예요. 화면이 본 8 과 달라요.
    //   3) 지우지 않고 409 와 "그사이 이 라벨을 붙인 날짜가 9개로 바뀌었어요..." 문장, 숫자 9 를 돌려줘요.
    //   4) 화면은 "날짜 9개"로 확인 창을 다시 띄워요.
    //   왜 이렇게 하나요: 사람은 "8개에서 빠진다"는 말을 보고 확인을 눌렀어요.
    //   실제로 9개에서 빠진다면 그 사람이 확인하지 않은 일을 하게 돼요.
    @Transactional
    public void delete(Long userId, Long labelId, Long shownDays, Long shownSchedules) {
        // 1단계. 회원 줄을 잠가요. 날짜에 라벨 붙이기도 같은 줄을 잠그니까, 지금부터는 날짜 수가 안 바뀌어요.
        lockUser(userId);
        // 2단계. 내 라벨이 맞는지 찾아요. 없거나 남의 것이면 404 예외가 나가요. (update 와 같은 방식이에요.)
        Label label = labelRepository.findByIdAndUserId(labelId, userId).orElseThrow(LabelService::notFound);
        // 3단계. 화면이 숫자를 보냈을 때만(null 이 아닐 때만) 날짜 수를 비교해요.
        // (문법) != 는 "같지 않다"예요.
        if (shownDays != null) {
            // 이 라벨이 지금 내 날짜 몇 개에 붙어 있는지 DB 에서 다시 세요.
            // (문법) long 은 소문자로 쓰면 "비어 있을 수 없는 정수", Long 은 null 이 될 수 있는 정수예요.
            long days = dayLabelRepository.countByUserIdAndLabelId(userId, labelId);
            // 다시 센 숫자가 화면이 본 숫자와 다르면 지우지 않고 409 로 거절해요.
            if (days != shownDays) {
                // 세 번째 칸은 까닭 이름, 네 번째 칸은 지금 숫자예요. 화면이 이 숫자로 다시 물어봐요.
                throw new LabelRuleException(HttpStatus.CONFLICT, "그사이 이 라벨을 붙인 날짜가 " + days
                        + "개로 바뀌었어요. 지우지 않았으니, 다시 확인한 뒤 지워 주세요.", DAY_COUNT_CHANGED, days);
            }
        }
        if (shownSchedules != null && !shownSchedules.equals(scheduleCounts(userId).getOrDefault(labelId, 0L))) {
            throw new LabelRuleException(HttpStatus.CONFLICT, "이 라벨을 붙인 일정 수가 바뀌었어요. 다시 확인해 주세요.",
                    DAY_COUNT_CHANGED, shownDays);
        }
        // 4단계. 먼저 날짜에 붙어 있던 이 라벨을 전부 떼요(day_labels 표에서 그 줄들을 지워요).
        dayLabelRepository.deleteByUserIdAndLabelId(userId, labelId);
        // 5단계. 그다음 라벨 자체를 labels 표에서 지워요.
        labelRepository.delete(label);
    }

    @Transactional
    public void delete(Long userId, Long labelId, Long shownDays) {
        delete(userId, labelId, shownDays, null);
    }

    // ------------------------------------------------------------------------------
    // delete (칸 두 개짜리): 날짜 수를 세지 않고 지우기
    // ------------------------------------------------------------------------------
    // [하는 일] 화면이 본 날짜 수와 비교하지 않고 바로 지워요.
    // [언제 불리나요] 서버 안의 자동 테스트만 써요. 사이트 화면에서는 이 메서드로 오지 않아요.
    // [받는 것] userId = 회원 번호 / labelId = 지울 라벨의 번호
    // (문법) 이름이 같은 메서드를 받는 칸의 개수만 다르게 두 개 만들 수 있어요.
    //        자바는 부를 때 넘긴 칸의 개수를 보고 어느 쪽인지 골라요.
    // 여기에도 @Transactional 을 붙인 까닭: 같은 클래스 안에서 위의 delete 를 부르면
    // 위 메서드에 붙은 @Transactional 이 걸리지 않아요. 그래서 이 메서드에도 따로 붙여서 묶음을 만들어요.
    @Transactional
    public void delete(Long userId, Long labelId) {
        // 위의 칸 세 개짜리 delete 를 부르면서 shownDays 자리에 null 을 넣어요. "세지 말고 지워라"는 뜻이에요.
        delete(userId, labelId, null);
    }

    // ------------------------------------------------------------------------------
    // reorder: 라벨 순서 바꾸기
    // ------------------------------------------------------------------------------
    // [하는 일] 내 라벨의 순서를 화면이 보낸 순서대로 다시 매겨요.
    // [언제 불리나요] 설정에서 라벨 옆 위, 아래 화살표를 누르면 LabelController 의 reorder 가 받아서 불러요.
    // [받는 것]
    //   userId = 회원 번호
    //   ids = 내 라벨 번호 전부를 원하는 순서대로 담은 목록 (예: [3, 1, 2]). 하나도 빠지면 안 돼요.
    //   previousIds = 화면이 보던 순서 (예: [1, 2, 3])
    // [돌려주는 것] 없어요. 안 될 때는 409 와 "라벨 목록이 바뀌었습니다. 새로고침한 뒤 다시 해 주세요."
    //   - 화면이 보던 순서가 지금 순서와 다를 때
    //     (다른 화면에서 순서를 바꾸거나 라벨을 더하고 지운 경우예요.)
    //   - ids 에 빠진 번호, 겹친 번호, 남의 라벨 번호가 있을 때
    // [예로 따라가 보기]
    //   지금 순서가 [1, 2, 3] 이고, 3번 라벨의 위 화살표를 눌러 ids 가 [1, 3, 2] 로 왔다면
    //   1) 회원 줄을 잠그고 지금 순서 [1, 2, 3] 을 꺼내요.  2) previousIds [1, 2, 3] 과 같아요. 통과.
    //   3) 개수도 3개로 같고 겹친 번호도 없어요. 통과.
    //   4) 1번 라벨의 순서 번호를 1, 3번 라벨을 2, 2번 라벨을 3 으로 바꿔요.
    @Transactional
    public void reorder(Long userId, List<Long> ids, List<Long> previousIds) {
        // 1단계. 회원 줄을 잠가요.
        lockUser(userId);
        // 2단계. 이 회원의 라벨을 지금 순서대로 전부 꺼내요.
        List<Label> labels = labelRepository.findByUserIdOrderBySortOrderAsc(userId);
        // 3단계. 꺼낸 라벨에서 번호만 뽑아 "지금 순서" 목록(nowIds)을 만들어요. 예: [1, 2, 3]
        List<Long> nowIds = new ArrayList<>();
        for (Label label : labels) {
            nowIds.add(label.getId());
        }
        // 4단계. 화면이 보던 순서가 지금 순서와 같은지 확인해요.
        // 목록끼리 equals 로 비교하면 들어 있는 값과 순서가 모두 같아야 같다고 봐요.
        // 화면이 previousIds 를 아예 안 보냈거나(null), 지금 순서와 다르면 거절해요.
        if (previousIds == null || !previousIds.equals(nowIds)) {
            throw stale();
        }
        // 5단계. 화면이 보낸 새 순서(ids)가 말이 되는지 확인해요.
        // 빠지거나, 겹치거나, 남의 번호가 섞였으면 다른 창에서 라벨이 바뀐 것으로 보고 거절해요.
        // - ids == null: 아예 안 보냈어요.
        // - ids.size() != labels.size(): 개수가 내 라벨 수와 달라요(빠졌거나 더 많아요).
        // - new HashSet<>(ids).size() != ids.size(): 겹친 번호가 있어요. HashSet 은 같은 값을 한 번만
        //   담아서, 거기에 옮겨 담았더니 개수가 줄었다면 겹친 것이 있었다는 뜻이에요.
        // 남의 번호가 섞였는지는 아래 7단계에서 걸러요.
        if (ids == null || ids.size() != labels.size() || new HashSet<>(ids).size() != ids.size()) {
            throw stale();
        }
        // 6단계. "라벨 번호 → 라벨 카드" 사전을 만들어요. 번호만 알면 카드를 바로 찾으려는 거예요.
        Map<Long, Label> byId = new HashMap<>();
        for (Label label : labels) {
            byId.put(label.getId(), label);
        }
        // 7단계. 새 순서(ids)를 앞에서부터 하나씩 돌면서 순서 번호를 새로 매겨요.
        // (문법) for (int i = 0; i < ids.size(); i++) 는 "i 를 0 부터 시작해서, 개수보다 작은 동안,
        //        한 번 돌 때마다 1 씩 늘리며 되풀이한다"예요. 목록의 자리는 0 번부터 세요.
        for (int i = 0; i < ids.size(); i++) {
            // ids 의 i 번째 번호를 꺼내고(ids.get(i)), 그 번호의 라벨 카드를 사전에서 찾아요.
            Label label = byId.get(ids.get(i));
            // 사전에 없는 번호라면 null 이 나와요. 내 라벨이 아닌 번호(남의 것이거나 지워진 것)라는 뜻이라 거절해요.
            // 여기서 예외가 나가면 앞에서 바꾼 순서 번호도 전부 없던 일이 돼요(@Transactional).
            if (label == null) {
                throw stale();
            }
            // 이 라벨의 순서 번호를 i + 1 로 바꿔요. 자리는 0 부터 세지만 순서 번호는 1 부터 매기려고 1 을 더해요.
            // save 를 따로 부르지 않아도 돼요. 트랜잭션 안에서 꺼낸 카드는, 값이 바뀌면
            // 묶음이 끝날 때 JPA(자바 객체와 DB 표를 이어 주는 도구)가 알아서 DB 에 적어 줘요.
            label.changeSortOrder(i + 1);
        }
    }

    // ------------------------------------------------------------------------------
    // hasName: 같은 이름의 라벨이 있는지
    // ------------------------------------------------------------------------------
    // [하는 일] 라벨 목록 안에 같은 이름(영어 대문자와 소문자는 같은 것으로 봐요)이 있는지 알려 줘요.
    // [언제 불리나요] 위의 create 와 update 가 "같은 이름 금지"를 확인할 때 불러요.
    // [받는 것]
    //   labels = 살펴볼 라벨 목록 / name = 찾는 이름 (예: "Gym")
    //   exceptId = 비교에서 뺄 라벨의 번호. 이름을 고치는 그 라벨 자신이에요. 뺄 것이 없으면 null.
    // [돌려주는 것] 있으면 true(참), 없으면 false(거짓)
    // [예로 따라가 보기]
    //   라벨이 "gym"(번호 3), "수업"(번호 5)이고 name 이 "Gym", exceptId 가 null 이면
    //   "gym" 과 "Gym" 은 대소문자만 달라서 같은 이름으로 보고 true 를 돌려줘요.
    //   exceptId 가 3 이면 3번은 건너뛰고, "수업"은 다르니까 false 를 돌려줘요.
    // (문법) static 은 객체를 만들지 않고도 쓸 수 있다는 표시예요. 이 메서드는 받은 것만 가지고
    //        계산하고 창고 담당을 쓰지 않아요. boolean 은 참 아니면 거짓만 담는 종류예요.
    //        앞에 public 도 private 도 없으면 같은 폴더(패키지) 안에서만 쓸 수 있어요.
    static boolean hasName(List<Label> labels, String name, Long exceptId) {
        // 목록의 라벨을 하나씩 꺼내서 살펴봐요.
        for (Label label : labels) {
            // (문법) && 는 "그리고"예요. 왼쪽과 오른쪽이 둘 다 맞아야 전체가 맞아요.
            // 왼쪽: 이 라벨이 "뺄 라벨"이 아니다. exceptId 가 null 이면 어떤 번호와도 같지 않아서 늘 맞아요.
            // 오른쪽: 이름이 같다. equalsIgnoreCase 는 대문자와 소문자를 가리지 않고 비교해요.
            if (!label.getId().equals(exceptId) && label.getName().equalsIgnoreCase(name)) {
                // 하나라도 찾으면 더 볼 필요가 없어서 바로 true 를 돌려주고 끝내요.
                return true;
            }
        }
        // 끝까지 돌았는데 못 찾았으면 false 를 돌려줘요.
        return false;
    }

    // ------------------------------------------------------------------------------
    // nextSortOrder: 새 라벨에 줄 순서 번호
    // ------------------------------------------------------------------------------
    // [하는 일] 지금 라벨들 중 가장 큰 순서 번호에 1 을 더해서 돌려줘요. 맨 뒤 자리 번호예요.
    // [언제 불리나요] 위의 create 가 새 라벨을 맨 뒤에 놓을 때 불러요.
    // [받는 것] labels = 이 회원의 라벨 목록
    // [돌려주는 것] 정수 하나 (예: 순서 번호가 1, 2, 5 이면 6. 라벨이 하나도 없으면 1)
    // 개수에 1 을 더하지 않고 가장 큰 번호에 1 을 더하는 까닭: 중간 라벨을 지우면 번호에 빈 곳이 생겨요.
    // 순서 번호가 1, 2, 5 일 때 개수(3)에 1 을 더한 4 를 주면 5 보다 앞에 가 버려요.
    static int nextSortOrder(List<Label> labels) {
        // 지금까지 본 것 중 가장 큰 순서 번호를 담을 칸이에요. 0 에서 시작해요.
        // (문법) int 는 정수를 담는 종류예요.
        int max = 0;
        // 라벨을 하나씩 보면서, 그 라벨의 순서 번호가 더 크면 max 를 그 값으로 바꿔요.
        // Math.max(가, 나) 는 둘 중 큰 쪽을 돌려주는 자바 기본 도구예요.
        for (Label label : labels) {
            max = Math.max(max, label.getSortOrder());
        }
        // 가장 큰 번호에 1 을 더해서 돌려줘요.
        return max + 1;
    }

    // ------------------------------------------------------------------------------
    // lockUser: 회원 줄 잠그기
    // ------------------------------------------------------------------------------
    // [하는 일] users 표에서 이 회원의 줄을 잠가요.
    //   이 트랜잭션(묶음)이 끝날 때까지 같은 회원의 다른 "바꾸는 요청"은 기다려요.
    //   식당으로 치면, 한 손님의 주문 여러 장을 동시에 처리하지 않고 한 장씩 차례로 처리하는 거예요.
    // [언제 불리나요] 위의 create, update, delete, reorder 가 맨 처음에 불러요.
    // [받는 것] userId = 잠글 회원의 번호
    // [돌려주는 것] 없어요. 잠그는 것이 목적이라, 찾은 회원은 쓰지 않아요.
    private void lockUser(Long userId) {
        // UserRepository 의 findByIdForUpdate 는 회원을 찾으면서 그 줄을 잠그는 메서드예요.
        // 괄호가 빈 orElseThrow() 는 "회원이 없으면 예외를 던져라"예요. 회원이 없으면 여기서 멈춰요.
        userRepository.findByIdForUpdate(userId).orElseThrow();
    }

    // 아래 셋은 자주 쓰는 "거절 신호(예외)"를 만들어 주는 작은 메서드예요.
    // 같은 문장을 여러 곳에 되풀이해 적지 않으려고 한곳에 모아 뒀어요.
    // 예외를 만들어서 돌려주기만 하고, 던지는 것(throw)은 부른 쪽이 해요.

    // notFound: "그런 라벨이 없다"는 예외를 만들어요.
    // HttpStatus.NOT_FOUND 는 404(그런 것이 없다는 뜻의 응답 번호)예요. 남의 라벨일 때도 이것을 써요.
    private static LabelRuleException notFound() {
        return new LabelRuleException(HttpStatus.NOT_FOUND, "라벨을 찾을 수 없습니다.");
    }

    // sameName: "같은 이름의 라벨이 이미 있다"는 예외를 만들어요. 409 예요. create 와 update 가 써요.
    private static LabelRuleException sameName() {
        return new LabelRuleException(HttpStatus.CONFLICT, "이미 같은 이름의 라벨이 있습니다.");
    }

    // stale: "화면이 보던 라벨 목록이 낡았다"는 예외를 만들어요. 409 예요. reorder 가 써요.
    // stale 은 영어로 "오래되어 지금과 맞지 않는"이라는 뜻이에요.
    private static LabelRuleException stale() {
        return new LabelRuleException(HttpStatus.CONFLICT, "라벨 목록이 바뀌었습니다. 새로고침한 뒤 다시 해 주세요.");
    }

}
