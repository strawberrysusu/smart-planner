package com.planner.calendar.search;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.DateTexts;
import com.planner.calendar.Schedule;
import com.planner.team.TeamMemberRepository;

@Service
public class CalendarSearchService {
    static final int MAX_PAGE = 10_000;
    private final EntityManager em;
    private final TeamMemberRepository members;

    public CalendarSearchService(EntityManager em, TeamMemberRepository members) {
        this.em = em;
        this.members = members;
    }

    public record Hit(Long id, Long ownerId, String title, LocalDate date, LocalDate matchDate, String startTime,
                      @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean allDay) {}
    public record Results(List<Hit> items, boolean hasNext) {}
    record Row(Long id, Long ownerId, String title, LocalDate date, LocalTime startTime, LocalTime endTime, Boolean allDay) {}

    @Transactional(readOnly = true)
    public Results search(Long viewer, boolean team, Long teamId, String term, LocalDate first, LocalDate last, int page, int size) {
        if (first != null && last != null && first.isAfter(last)) return new Results(List.of(), false);
        if (team) {
            var membership = teamId == null ? members.findFirstByUserIdOrderByJoinedAtAscIdAsc(viewer)
                    : members.findByTeamIdAndUserId(teamId, viewer);
            if (membership.isEmpty()) return new Results(List.of(), false);
            teamId = membership.get().getTeamId();
        }
        StringBuilder hql = new StringBuilder("select s.id, s.userId, s.title, s.scheduleDate, s.startTime, s.endTime, s.allDay from Schedule s where ");
        hql.append(team
                ? "s.userId in (select m.userId from TeamMember m where m.teamId = :team)"
                        + " and :team member of s.teamIds and (s.privateToMe is null or s.privateToMe = false)"
                : "s.userId = :viewer");
        if (!term.isEmpty()) {
            hql.append(" and (locate(lower(:term), lower(s.title)) > 0")
                    .append(" or locate(lower(:term), lower(s.address)) > 0");
            hql.append(team
                    ? " or (s.memoShared = true and locate(lower(:term), lower(s.memo)) > 0)"
                    : " or locate(lower(:term), lower(s.memo)) > 0");
            hql.append(")");
        }
        if (last != null) hql.append(" and s.scheduleDate <= :last");
        if (first != null) hql.append("""
                 and (s.scheduleDate >= :first or s.endDate > :first
                   or (s.endDate = :first and (s.endTime is null or s.endTime <> :midnight))
                   or (s.endDate is null and s.scheduleDate = :previous and s.endTime < s.startTime and s.endTime <> :midnight))
                """);
        hql.append(" order by s.scheduleDate, s.startTime, s.id");
        var query = em.createQuery(hql.toString(), Row.class).setParameter(team ? "team" : "viewer", team ? teamId : viewer);
        if (!term.isEmpty()) query.setParameter("term", term);
        if (last != null) query.setParameter("last", last);
        if (first != null) query.setParameter("first", first).setParameter("previous", first.minusDays(1)).setParameter("midnight", LocalTime.MIDNIGHT);
        List<Row> rows = query.setFirstResult(page * size).setMaxResults(size + 1).getResultList();
        return new Results(rows.stream().limit(size).map(r -> new Hit(r.id(), r.ownerId(), r.title(), r.date(),
                first != null && first.isAfter(r.date()) ? first : r.date(), DateTexts.formatTime(r.startTime()),
                r.id() != null && Schedule.resolveAllDay(r.allDay(), r.startTime(), r.endTime()))).toList(),
                rows.size() > size && page < MAX_PAGE);
    }
}
