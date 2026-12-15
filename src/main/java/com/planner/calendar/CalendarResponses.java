// ====================================================================================
// 이 파일 한눈에 보기: CalendarResponses.java
// ====================================================================================
// [한마디로]
// 캘린더 화면과 서버가 주고받는 글자 양식(JSON)의 모양을 모아 둔 파일이에요.
// 식당으로 치면 주문서 양식(화면이 보내는 것)과 영수증 양식(서버가 돌려주는 것)을 한 서랍에 모아
// 둔 거예요. 양식마다 어떤 칸이 있는지 여기에 적혀 있어요.
//
// [왜 필요한가요]
// 칸 이름과 종류가 정해져 있어야 화면과 서버가 서로 말이 통해요. 또 DB 에서 꺼낸 카드(엔티티)를
// 그대로 내보내지 않고, 보여 줄 칸만 골라 담아서 내보내는 일도 여기서 해요. 특히 팀 캘린더에서는
// 남의 "나만 보기" 일정의 제목, 메모, 주소 같은 것을 여기서 걸러 내요.
//
// [사이트에서 언제 실행되나요]
// 캘린더 화면이 한 달 치를 받아 올 때, 날짜에 라벨을 붙일 때, 일정을 만들고 고칠 때 쓰여요.
// 팀 캘린더 화면이 팀원의 일정을 받을 때도 TeamScheduleResponse 가 쓰여요.
//
// [앞뒤로 이어지는 파일]
// CalendarController(와 CalendarService), TeamService 가 이 양식을 받고 만들어요.
// 이 파일은 DayLabel, Schedule(엔티티), DateTexts, LabelResponse 를 불러요.
//
// [이 파일에 나오는 낯선 말]
// - JSON: 데이터를 글자로 적는 양식이에요. {"email":"a@example.com"} 처럼 이름과 값을 짝지어 적어요.
// - record: 데이터를 담기만 하는 간단한 클래스예요. 칸 이름만 적으면 나머지는 자바가 만들어 줘요.
// - 엔티티(Entity): DB 장부의 한 줄을 자바로 옮겨 적은 카드예요. (여기서는 DayLabel, Schedule)
// - null: "비어 있음"이에요. 아무것도 가리키지 않는 상태예요.
// - static: 객체를 만들지 않고도 쓸 수 있다는 표시예요.
// - 판 번호(revision): 일정이 고쳐질 때마다 올라가는 번호예요. 낡은 화면이 새 내용을 덮어쓰지 못하게 해요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 이 파일은 calendar 폴더(패키지)에 있어요. 캘린더(날짜 라벨과 일정)에 관한 코드를 모아 둔 곳이에요.
package com.planner.calendar;

// [가져오기(import)]
// - List: 여러 값을 담는 자바 기본 도구
// - LabelResponse: 라벨 하나를 화면에 보여 줄 때의 영수증 양식 (label 폴더에 있어요)
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.planner.label.LabelResponse;
import com.planner.spoon.SpoonService;

// 캘린더 화면과 주고받는 값의 모양을 모아 둔 곳
//
// (문법) 이 클래스는 양식을 담아 두는 서랍일 뿐이라서, 아래 생성자를 private(이 클래스 안에서만
// 쓸 수 있음)으로 막고 안을 비워 뒀어요. 밖에서 new CalendarResponses() 로 만들 일이 없어요.
// 양식(record)들은 이 클래스 안에 들어 있어서 CalendarResponses.ScheduleRequest 처럼 불러요.
public final class CalendarResponses {

    private CalendarResponses() {
    }

    // 한 달 치 내 캘린더: 내 라벨 목록, 날짜별 라벨, 일정을 한 영수증에 담아요.
    // 그 달과 겹치는 일정은 한 번만 담고 원래 시작일·종료일을 보낸다.
    // 그래서 지난달에 시작해 이달로 이어지는 일정의 date 는 지난달 날짜 그대로예요.
    // month 는 "2026-12" 같은 글자예요.
    // (문법) List<LabelResponse> 의 < > 는 상자에 무엇을 담는지 적는 표시예요.
    // "라벨 영수증들의 목록"이라는 뜻이에요.
    public record MonthResponse(String month, List<LabelResponse> labels, List<DayLabelResponse> dayLabels,
            List<ScheduleResponse> schedules) {
    }

    // 날짜 하나에 붙은 라벨. date = "2026-12-09", labelId = 붙은 라벨의 번호
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DayLabelResponse(String date, Long labelId, String customName, String customColor,
            String customRevision) {

        // DB 에서 꺼낸 카드(DayLabel)를 영수증 양식으로 옮겨 담아요.
        // 날짜는 toString() 으로 "2026-12-09" 같은 글자로 바꿔요.
        public static DayLabelResponse from(DayLabel dayLabel) {
            return new DayLabelResponse(dayLabel.getLabelDate().toString(), dayLabel.getLabelId(),
                    dayLabel.getCustomName(), dayLabel.getCustomColor(), dayLabel.getCustomRevision());
        }
    }

    // 내 일정 하나. startTime, endTime = "09:30" (endTime 은 없을 수 있다).
    // remindMinutes = 시작 몇 분 전에 알릴지 (없으면 null), privateToMe = "나만 보기" 일정인지,
    // revision = 판 번호 (화면이 고치기·지우기 때 그대로 돌려보낸다)
    // endDate가 null이면 예전 단일/야간 일정, 아니면 입력한 종료 날짜다.
    // 덧붙이는 칸: memo = 메모, memoShared = 메모를 팀원에게 보여 줄지, address = 장소 주소,
    // meetingUrl = 온라인 회의 주소, eventColor = 일정에 붙인 색 이름 (예: blue). 없으면 null 이에요.
    // 판 번호는 일정이 고쳐질 때마다 올라가요. 낡은 화면이 새 내용을 덮어쓰지 못하게 하려는 번호예요.
    // customLabelName, customLabelColor = 이 일정에만 붙인 '기타' 라벨의 이름과 색 (없으면 null),
    // labelIds = 이 일정에 붙인 라벨 번호들, completed = 완료했는지, spoonReward = 완료하면 받을 스푼
    public record ScheduleResponse(Long id, String date, String endDate, String startTime, String endTime, String title,
            Integer remindMinutes, boolean privateToMe, long revision, String memo, boolean memoShared,
            String address, String meetingUrl, String eventColor, List<Long> labelIds, boolean completed,
            int spoonReward, String customLabelName, String customLabelColor) {

        // DB 에서 꺼낸 일정 카드(Schedule)를 영수증 양식으로 옮겨 담아요. 칸을 순서대로 하나씩 옮겨요.
        // 종료 날짜는 아래 endDateOf, 시각은 DateTexts.formatTime 으로 "09:30" 같은 글자로 바꿔요.
        // 끝 시각이 없으면 null 이 돼요.
        public static ScheduleResponse from(Schedule schedule) {
            return new ScheduleResponse(schedule.getId(), schedule.getScheduleDate().toString(), endDateOf(schedule),
                    DateTexts.formatTime(schedule.getStartTime()), DateTexts.formatTime(schedule.getEndTime()),
                    schedule.getTitle(), schedule.getRemindMinutes(), schedule.isPrivateToMe(), schedule.getRevision(),
                    schedule.getMemo(), schedule.isMemoShared(), schedule.getAddress(), schedule.getMeetingUrl(), schedule.getEventColor(),
                    schedule.getLabelIds(), schedule.isCompleted(), schedule.getSpoonReward(),
                    schedule.getCustomLabelName(), schedule.getCustomLabelColor());
        }
    }

    // 완료 버튼을 눌렀을 때 화면이 보내는 값. completed = 완료(true)인지 취소(false)인지, revision = 화면이 받은 판 번호
    public record CompletionRequest(Boolean completed, Long revision) {
    }

    // 완료 처리의 답. grantedSpoons = 이번에 새로 받은 스푼, alreadyRewarded = 전에 이미 보상을 처리한 일정인지
    public record CompletionResponse(ScheduleResponse schedule, int grantedSpoons, boolean alreadyRewarded,
            SpoonService.Status spoons) {
    }

    // 팀 캘린더에 보이는 일정 하나. 알림 설정은 팀원에게 보내지 않는다.
    // 남의 "나만 보기" 일정은 제목 대신 "비공개 일정"이 들어가고 일정 번호(id)도 보내지 않는다(null). 시간은 보인다.
    // 번호가 그대로면, 공유일 때 본 일정이 나중에 "나만 보기"로 바뀌어도 같은 번호로 어디로 옮겼는지 알아볼 수 있었다 (독립 리뷰 D12)
    // 이 양식에도 종료 날짜(endDate)와 덧붙이는 칸(메모·주소·회의 주소·색)이 있어요.
    // 남의 "나만 보기" 일정이면 그 칸들도 비워서(null) 보내요. 메모는 주인이 "팀원에게 공유"를 켠
    // 때만 팀원에게 가고, 주인이 자기 일정을 볼 때는 공유 여부와 상관없이 보여요.
    // labelId = 이 일정에 따로 정한 라벨 번호 (없으면 null). '기타'는 이름 없이 번호(-1)만 보내요.
    public record TeamScheduleResponse(Long id, String date, String endDate, String startTime, String endTime, String title,
            boolean privateToMe, String memo, boolean memoShared, String address, String meetingUrl, String eventColor,
            Long labelId) {

        // 숨긴 일정의 제목 자리에 대신 들어가는 글자예요.
        // (문법) public static final 은 바꿀 수 없는 공용 값이에요.
        public static final String HIDDEN_TITLE = "비공개 일정";

        // viewerId = 팀 캘린더를 보는 사람. 자기 일정은 "나만 보기"여도 제목과 번호가 그대로 보인다
        public static TeamScheduleResponse from(Schedule schedule, Long viewerId) {
            // 1단계. 일정의 주인이 지금 보는 사람인지(owner), 숨겨야 하는지(hidden)를 정해요.
            // hidden 은 "나만 보기" 일정이고 주인이 내가 아닐 때만 true 예요.
            // (문법) && 는 "그리고"예요. 양쪽이 모두 맞아야 전체가 맞아요. ! 는 "아니다"예요.
            boolean owner = schedule.getUserId().equals(viewerId);
            boolean hidden = schedule.isPrivateToMe() && !owner;
            // 2단계. 양식에 담아요. (문법) 조건 ? A : B 는 "조건이 맞으면 A, 아니면 B"예요.
            // 숨길 때는 번호, 제목, 주소, 회의 주소, 색을 가려요. 메모는 숨기지 않는 일정이면서 주인이거나
            // 공유가 켜져 있을 때만 담고, 공유 표시(memoShared)도 숨기지 않을 때만 켜서 보내요.
            return new TeamScheduleResponse(hidden ? null : schedule.getId(), schedule.getScheduleDate().toString(), endDateOf(schedule),
                    DateTexts.formatTime(schedule.getStartTime()), DateTexts.formatTime(schedule.getEndTime()),
                    hidden ? HIDDEN_TITLE : schedule.getTitle(), schedule.isPrivateToMe(),
                    !hidden && (owner || schedule.isMemoShared()) ? schedule.getMemo() : null,
                    !hidden && schedule.isMemoShared(), hidden ? null : schedule.getAddress(),
                    hidden ? null : schedule.getMeetingUrl(), hidden ? null : schedule.getEventColor(),
                    hidden ? null : labelIdOf(schedule));
        }

        private static Long labelIdOf(Schedule schedule) {
            if (schedule.getCustomLabelName() != null) {
                return DayLabel.CUSTOM_ID;
            }
            return schedule.getLabelIds().isEmpty() ? null : schedule.getLabelIds().get(0);
        }
    }

    // 종료 날짜를 글자로 바꿔요. 없으면(예전 방식 일정) null 이에요. 위 두 양식이 같이 써요.
    private static String endDateOf(Schedule schedule) {
        return schedule.getEndDate() == null ? null : schedule.getEndDate().toString();
    }

    // 날짜에 라벨을 붙일 때 화면이 보내는 주문서 양식이에요.
    // previousLabelId = 화면이 그 날짜에 보던 라벨 번호 (없었으면 0). 꼭 있어야 한다
    // 그사이 다른 화면에서 바뀌었는지 서버가 비교하는 데 써요.
    public record DayLabelRequest(Long labelId, Long previousLabelId, String customName, String customColor,
            String previousCustomRevision) {
    }

    // 일정을 만들거나 고칠 때 화면이 보내는 주문서 양식이에요. 새로 생긴 칸: endDate = 종료 날짜(없으면
    // 하루짜리 일정), memo·memoShared·address·meetingUrl·eventColor = 위 일정 양식의 덧붙이는 칸들이에요.
    // remindMinutes 는 없어도 된다(null = 알림 없음).
    // 만들 때는 privateToMe 가 없어도 된다(null = 팀원에게 공유). revision 은 쓰지 않는다.
    // requestId 는 만들 때만 쓴다: "일정 추가" 한 번마다 화면이 만든 요청 번호 (없어도 된다, 아래 CalendarController 참고).
    // 고칠 때는 privateToMe 와 revision(화면이 받은 판 번호)이 꼭 있어야 한다. 빠지면 400 이다
    // ("나만 보기"가 빠진 고치기를 공유로 보면, 숨겨 둔 일정이 모르는 사이에 팀원에게 보이게 되기 때문이다)
    // customLabelName, customLabelColor 는 이 일정에만 쓸 '기타' 라벨이다. 빠지면(null) 그대로 두고, 이름이 ""이면 뗀다.
    // labelIds 는 일정에 붙일 라벨 번호들이다. 고칠 때 빠지면(null) 붙어 있던 라벨을 그대로 둔다
    public record ScheduleRequest(String date, String endDate, String startTime, String endTime, String title,
            Integer remindMinutes, Boolean privateToMe, Long revision, String requestId, String memo, Boolean memoShared,
            String address, String meetingUrl, String eventColor, Boolean preventDuplicate,
            List<Long> labelIds, String customLabelName, String customLabelColor) {
        // 덧붙이는 다섯 칸(메모, 공유 여부, 주소, 회의 주소, 색)을 묶음(Schedule.Details)으로 만들어요.
        // 묶을 때 글자 수와 회의 주소 모양을 검사하고, 어긋나면 400 으로 거절해요(Schedule 의 Details).
        public Schedule.Details details() {
            return new Schedule.Details(memo, memoShared, address, meetingUrl, eventColor,
                    customLabelName, customLabelColor);
        }
    }

}
