package com.planner.calendar.search;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.CalendarResponses.TeamScheduleResponse;
import com.planner.calendar.DateTexts;

@Service
public class CalendarSearchService {
    static final int MAX_PAGE = 10_000;
    private final EntityManager em;

    public CalendarSearchService(EntityManager em) { this.em = em; }

    public record Hit(Long id, Long ownerId, String title, LocalDate date, LocalDate matchDate, String startTime) {}
    public record Results(List<Hit> items, boolean hasNext) {}
    record Row(Long id, Long ownerId, String title, LocalDate date, LocalTime startTime) {}

    @Transactional(readOnly = true)
    public Results search(Long viewer, boolean team, String term, LocalDate first, LocalDate last, int page, int size) {
        if (first != null && last != null && first.isAfter(last)) return new Results(List.of(), false);
        // 같은 표시 제목을 결과와 검색 조건 양쪽에 쓴다. 비공개 원제목의 일부도 결과 유무로 추측할 수 없다.
        String hidden = "s.privateToMe = true and s.userId <> :viewer";
        String title = team ? "(case when " + hidden + " then :hiddenTitle else s.title end)" : "s.title";
        String id = team ? "case when " + hidden + " then null else s.id end" : "s.id";
        StringBuilder hql = new StringBuilder("select " + id + ", s.userId, " + title + ", s.scheduleDate, s.startTime from Schedule s where ");
        // 조회 시점의 팀 소속만 허용. 요청에서 회원/팀 번호 목록을 받지 않는다.
        hql.append(team ? "s.userId in (select m.userId from TeamMember m where m.teamId in (select me.teamId from TeamMember me where me.userId = :viewer))" : "s.userId = :viewer");
        if (!term.isEmpty()) hql.append(" and locate(lower(:term), lower(" + title + ")) > 0");
        if (last != null) hql.append(" and s.scheduleDate <= :last");
        if (first != null) hql.append("""
                 and (s.scheduleDate >= :first or s.endDate > :first
                   or (s.endDate = :first and (s.endTime is null or s.endTime <> :midnight))
                   or (s.endDate is null and s.scheduleDate = :previous and s.endTime < s.startTime and s.endTime <> :midnight))
                """);
        hql.append(" order by s.scheduleDate, s.startTime, s.id");
        var query = em.createQuery(hql.toString(), Row.class).setParameter("viewer", viewer);
        if (team) query.setParameter("hiddenTitle", TeamScheduleResponse.HIDDEN_TITLE);
        if (!term.isEmpty()) query.setParameter("term", term);
        if (last != null) query.setParameter("last", last);
        if (first != null) query.setParameter("first", first).setParameter("previous", first.minusDays(1)).setParameter("midnight", LocalTime.MIDNIGHT);
        List<Row> rows = query.setFirstResult(page * size).setMaxResults(size + 1).getResultList();
        return new Results(rows.stream().limit(size).map(r -> new Hit(r.id(), r.ownerId(), r.title(), r.date(),
                first != null && first.isAfter(r.date()) ? first : r.date(), DateTexts.formatTime(r.startTime()))).toList(),
                rows.size() > size && page < MAX_PAGE);
    }
}
