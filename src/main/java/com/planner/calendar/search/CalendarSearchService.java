// ====================================================================================
// 이 파일 한눈에 보기: CalendarSearchService.java
// ====================================================================================
// [한마디로]
// 일정 검색을 처리하는 주방이에요. 식당 예약 장부에서 손님에게 보여 줄 수 있는 정보만 골라
// 날짜·시각 순으로 한 페이지씩 내줘요. 비공개인 동료 일정은 제목으로도 알아낼 수 없도록 해요.
//
// [사이트에서 언제 실행되나요]
// 검색창에서 개인·팀 캘린더를 고르고 제목·메모·장소나 날짜를 찾을 때 CalendarSearchController 가 search 를 불러요.
// 예를 들어 12월 31일 밤 10시부터 1월 1일 새벽 6시까지의 일정은 1월 1일을 검색해도 나와야 해요.
//
// [앞뒤로 이어지는 파일]
// 검색창(SearchModal.tsx) → CalendarSearchController(조건 검사) → 이 파일 → DB(저장된 장부).
// Schedule 에 설정된 조건이 휴지통의 일정을 빼고, TeamScheduleResponse 에서 가릴 때 쓸 제목을 가져와요.
//
// [이 파일에 나오는 낯선 말]
// - HQL 은 자바의 일정(Schedule)·팀원(TeamMember) 같은 이름으로 저장된 자료를 찾는 문장이에요.
// - select 는 읽을 칸, from 은 어느 자료인지, where 는 고를 조건, order by 는 정렬 순서를 뜻해요.
// - 검색 결과 한 줄에 원래 시작일(date)과 클릭하면 찾아갈 날짜(matchDate)가 함께 들어가요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// 검색창에서 받은 일을 처리하는 search 묶음이에요.
package com.planner.calendar.search;

// LocalDate 는 날짜, LocalTime 은 시각, List 는 순서가 있는 목록이에요.
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

// EntityManager 는 자바에서 장부를 읽고 쓸 때 쓰는 도구예요. 아래에서는 em 으로 줄여 불러요.
import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.CalendarResponses.TeamScheduleResponse;
import com.planner.calendar.DateTexts;

// @Service 는 실제 검색 규칙을 처리하는 담당자라는 이름표예요. 스프링이 미리 준비해요.
@Service
public class CalendarSearchService {
    // 페이지는 0번부터 10,000번까지예요. 숫자 속 _ 는 읽기 편하게 자릿수를 나눈 표시예요.
    static final int MAX_PAGE = 10_000;
    private final EntityManager em;

    // 생성자에서 장부를 읽는 도구를 받아 this.em 칸에 보관해요.
    public CalendarSearchService(EntityManager em) { this.em = em; }

    // record 는 관련된 값들을 한데 담아요. Hit 은 일정 번호, 소유자 번호, 제목과 날짜·시각이 담긴 결과 한 건이에요.
    public record Hit(Long id, Long ownerId, String title, LocalDate date, LocalDate matchDate, String startTime,
                      @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean allDay) {}
    // Results 는 이번에 보여 줄 목록과 다음 페이지가 있는지(true/false)를 함께 담아요.
    public record Results(List<Hit> items, boolean hasNext) {}
    // Row 는 DB 에서 갓 꺼낸 한 줄이에요. 아직 클릭할 날짜를 계산하기 전이고 시각도 글자로 바꾸기 전이에요.
    record Row(Long id, Long ownerId, String title, LocalDate date, LocalTime startTime, LocalTime endTime) {}

    // search 의 viewer 는 로그인한 회원 번호, team 은 팀 검색 여부, term 은 제목·메모·장소에서 찾을 글자예요.
    // first 와 last 는 검색의 첫날과 마지막 날이에요. readOnly=true 는 장부를 읽기만 할 거라는 표시예요.
    @Transactional(readOnly = true)
    public Results search(Long viewer, boolean team, String term, LocalDate first, LocalDate last, int page, int size) {
        // 1단계. 예를 들어 검색어는 1월인데 2월 안에서만 찾으라면 겹치는 날이 없어요. 빈 목록으로 끝내요.
        if (first != null && last != null && first.isAfter(last)) return new Results(List.of(), false);
        // 2단계. 팀원만 볼 수 있게 공개된 일정과 "나만 보기" 일정을 구별해요.
        // 같은 표시 제목을 결과와 검색 조건 양쪽에 쓴다. 비공개 원제목의 일부도 결과 유무로 추측할 수 없다.
        // <> 는 서로 다르다는 뜻이에요. 나만 보기이고 주인이 나와 다르면 제목을 숨겨야 해요.
        String hidden = "s.privateToMe = true and s.userId <> :viewer";
        // team ? A : B 는 팀 검색이면 A, 개인 검색이면 B 를 골라요. case when 은 장부의 각 줄에 적용할 조건이에요.
        String title = team ? "(case when " + hidden + " then :hiddenTitle else s.title end)" : "s.title";
        // 다른 사람의 비공개 일정은 제목을 "비공개 일정"으로 바꾸고, 일정 번호도 비워요. 내 것이라면 둘 다 볼 수 있어요.
        String id = team ? "case when " + hidden + " then null else s.id end" : "s.id";
        // StringBuilder 는 글자를 이어 붙이는 도구예요. s 는 이 문장 안에서 Schedule 을 짧게 부르는 이름이에요.
        StringBuilder hql = new StringBuilder("select " + id + ", s.userId, " + title + ", s.scheduleDate, s.startTime, s.endTime from Schedule s where ");
        // 3단계. 개인 검색은 내 것만, 팀 검색은 현재 내가 속한 팀의 회원 번호를 다시 찾아 그 사람들의 일정만 골라요.
        // 조회 시점의 팀 소속만 허용. 요청에서 회원/팀 번호 목록을 받지 않는다.
        hql.append(team ? "s.userId in (select m.userId from TeamMember m where m.teamId in (select me.teamId from TeamMember me where me.userId = :viewer))" : "s.userId = :viewer");
        // 검색어가 있으면 양쪽을 소문자로 바꾼 뒤 글자가 들어 있는지 봐요. locate 는 찾으면 1 이상의 위치를 돌려줘요.
        // 제목 자체를 가린 뒤 비교하므로 원래 제목이 "병원"이어도 동료가 "병원"을 검색해서 찾아낼 수 없어요.
        if (!term.isEmpty()) {
            hql.append(" and (locate(lower(:term), lower(").append(title).append(")) > 0")
                    .append(" or ((s.userId = :viewer or s.privateToMe = false) and (")
                    .append("locate(lower(:term), lower(s.address)) > 0")
                    .append(" or ((s.userId = :viewer or s.memoShared = true) and locate(lower(:term), lower(s.memo)) > 0))))");
        }
        // 4단계. 마지막 날 뒤에 시작하는 일정은 빼요.
        if (last != null) hql.append(" and s.scheduleDate <= :last");
        // 첫날보다 먼저 시작했어도 그날까지 이어지면 포함해요. 아래 큰따옴표 세 개 사이가 한 문장이에요.
        // 끝 날짜가 적혀 있으면 끝 날짜와 시각을 함께 봐요. 종료일 없이 전날 시작한 야간 일정도 살펴봐요.
        // 예를 들어 어제 22시부터 오늘 06시까지면 포함해요. 오늘 00시에 딱 끝나면 오늘 쓴 시간이 없어서 빼요.
        if (first != null) hql.append("""
                 and (s.scheduleDate >= :first or s.endDate > :first
                   or (s.endDate = :first and (s.endTime is null or s.endTime <> :midnight))
                   or (s.endDate is null and s.scheduleDate = :previous and s.endTime < s.startTime and s.endTime <> :midnight))
                """);
        // 5단계. 시작 날짜와 시각까지 같으면 일정 번호로 순서를 정해요. 같은 목록의 다음 페이지를 읽을 때도 순서가 일정해요.
        hql.append(" order by s.scheduleDate, s.startTime, s.id");
        // :viewer 같은 빈자리에 setParameter 로 값을 넣어요. 검색어는 문장의 명령과 구분해서 값으로 전달해요.
        var query = em.createQuery(hql.toString(), Row.class).setParameter("viewer", viewer);
        // 앞에서 문장에 넣은 조건만 값을 채워요. 개인 검색에는 가릴 제목이 필요 없어요.
        if (team) query.setParameter("hiddenTitle", TeamScheduleResponse.HIDDEN_TITLE);
        if (!term.isEmpty()) query.setParameter("term", term);
        if (last != null) query.setParameter("last", last);
        // 첫날을 판단할 때 쓰는 전날 날짜와 자정(00시)도 같이 넣어요.
        if (first != null) query.setParameter("first", first).setParameter("previous", first.minusDays(1)).setParameter("midnight", LocalTime.MIDNIGHT);
        // 6단계. 예를 들어 page=1, size=20 이면 앞 20건을 건너뛰고 21건까지 읽어요.
        // 마지막 한 건은 다음 페이지가 있는지 알아볼 때만 써요.
        List<Row> rows = query.setFirstResult(page * size).setMaxResults(size + 1).getResultList();
        // stream 으로 한 줄씩 보고 limit 으로 이번 분량만 남겨요. map 은 Row 를 화면용 Hit 으로 바꿔요.
        return new Results(rows.stream().limit(size).map(r -> new Hit(r.id(), r.ownerId(), r.title(), r.date(),
                // 시작이 검색 기간보다 이르면 검색 첫날로 이동해요. 12월부터 이어진 일정을 1월 검색에서 눌러도 1월을 보여 줘요.
                first != null && first.isAfter(r.date()) ? first : r.date(), DateTexts.formatTime(r.startTime()),
                r.id() != null && LocalTime.MIDNIGHT.equals(r.startTime()) && LocalTime.of(23, 59).equals(r.endTime()))).toList(),
                // 남는 한 건이 있고 페이지 번호도 한도 안일 때만 다음 페이지가 있다고 알려 줘요.
                rows.size() > size && page < MAX_PAGE);
    }
}
