package com.planner.calendar.collab;

import java.time.*;
import java.util.*;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.calendar.ScheduleTimeChanged;
import com.planner.common.RuleException;
import com.planner.notification.Notification;
import com.planner.notification.NotificationRepository;
import com.planner.team.TeamMember;
import com.planner.team.TeamRepository;
import com.planner.user.User;
import jakarta.persistence.EntityManager;

@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class CollabService {
    static final int MEMBER_LIMIT=12, PAGE=30, ROW_LIMIT=1500;
    public record Member(long id,String nickname) {}
    public record Guest(long userId,String nickname,String reply) {}
    public record Received(long id, String host, LocalDate date, LocalTime start, LocalDate endDate, LocalTime end,
                           String reply, Boolean allDay) {
        public Received { allDay = Schedule.resolveAllDay(allDay, start, end); }
    }
    public record Meeting(long id, String host, LocalDate date, LocalTime start, LocalDate endDate, LocalTime end,
                          Boolean allDay) {
        public Meeting { allDay = Schedule.resolveAllDay(allDay, start, end); }
    }
    // 변경 전 시간에 대한 응답을 거절하려면 초대받은 사람이 본 시간이 필요하다.
    public record Seen(LocalDate date,LocalTime start, LocalDate endDate, LocalTime end, Boolean allDay) {}
    public record OwnerView(boolean away,List<Guest> guests) {}
    public record Check(boolean conflict,boolean awayConflict) {}
    public record Slot(LocalDateTime start, LocalDateTime end) {}
    record Busy(MeetingWindow window, boolean away) {}
    private final EntityManager em;
    private final ScheduleRepository schedules;
    private final TeamRepository teams;
    private final NotificationRepository notifications;
    private final Clock clock;
    public CollabService(EntityManager em,ScheduleRepository schedules,TeamRepository teams,
            NotificationRepository notifications,Clock clock) {
        this.em=em; this.schedules=schedules; this.teams=teams; this.notifications=notifications; this.clock=clock;
    }

    static RuleException missing() { return new RuleException(HttpStatus.NOT_FOUND,"대상을 찾을 수 없습니다."); }
    static RuleException bad(String text) { return new RuleException(HttpStatus.BAD_REQUEST,text); }

    // 쓰기 요청은 가입·탈퇴와 같은 팀 행을 잠근 뒤 소속을 다시 확인한다.
    private TeamMember membership(long user,Long teamId,boolean lock) {
        long team=teamId!=null?teamId:firstTeam(user);
        if(lock) teams.findByIdForUpdate(team).orElseThrow(CollabService::missing);
        return em.createQuery("from TeamMember m where m.teamId=:t and m.userId=:u",TeamMember.class)
                .setParameter("t",team).setParameter("u",user).getResultList().stream().findFirst().orElseThrow(CollabService::missing);
    }

    // 팀을 고르지 않은 예전 화면의 요청은 가장 먼저 들어간 팀으로 본다.
    private long firstTeam(long user) {
        return em.createQuery("select m.teamId from TeamMember m where m.userId=:u order by m.joinedAt,m.id",Long.class)
                .setParameter("u",user).setMaxResults(1).getResultList().stream().findFirst().orElseThrow(CollabService::missing);
    }

    // 초대는 보낸 팀에 묶여 있으므로 지금 보고 있는 팀이 아니라 초대한 팀을 잠근다.
    private void lockTeamOf(MeetingInvite invitation) {
        teams.findByIdForUpdate(invitation.host.getTeamId()).orElseThrow(CollabService::missing);
        if(em.createQuery("select count(i) from MeetingInvite i where i.id=:id",Long.class)
                .setParameter("id",invitation.id).getSingleResult()==0) throw missing();
    }

    private static void checkSelection(List<Long> users,long me) {
        if(users==null || users.isEmpty() || users.size()>MEMBER_LIMIT || users.stream().anyMatch(x->x==null||x<=0||x==me)
                || new HashSet<>(users).size()!=users.size()) throw bad("다른 팀원을 1~12명 선택해 주세요.");
    }

    private List<TeamMember> targets(TeamMember me,List<Long> users) {
        checkSelection(users,me.getUserId());
        var rows=em.createQuery("from TeamMember m where m.teamId=:t and m.userId in :users",TeamMember.class)
                .setParameter("t",me.getTeamId()).setParameter("users",users).getResultList();
        if(rows.size()!=users.size()) throw missing();
        return rows;
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public List<Member> members(long user,Long teamId,long after) {
        long team=teamId!=null?teamId:em.createQuery("select m.teamId from TeamMember m where m.userId=:u order by m.joinedAt,m.id",Long.class)
                .setParameter("u",user).setMaxResults(1).getResultList().stream().findFirst().orElse(-1L);
        return em.createQuery("""
                select other.userId,u.nickname from TeamMember me join TeamMember other on other.teamId=me.teamId
                join User u on u.id=other.userId where me.userId=:user and me.teamId=:team and other.userId<>:user and other.userId>:after
                order by other.userId
                """,Member.class).setParameter("user",user).setParameter("team",team).setParameter("after",after).setMaxResults(PAGE).getResultList();
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public OwnerView owner(long user,long id) {
        schedules.findByIdAndUserId(id,user).orElseThrow(CollabService::missing);
        var away=em.createQuery("select count(a) from AwayMarker a where a.schedule.id=:id",Long.class)
                .setParameter("id",id).getSingleResult()>0;
        var guests=em.createQuery("""
                select g.userId,u.nickname,i.reply from MeetingInvite i join i.guest g join i.host h join User u on u.id=g.userId
                where h.userId=:user and i.schedule.id=:id and h.teamId=g.teamId order by g.userId
                """,Guest.class).setParameter("user",user).setParameter("id",id).setMaxResults(MEMBER_LIMIT).getResultList();
        return new OwnerView(away,guests);
    }

    public void away(long user,long id,boolean enabled) {
        Schedule schedule=schedules.findByIdAndUserIdForUpdate(id,user).orElseThrow(CollabService::missing);
        var marker=em.createQuery("from AwayMarker a where a.schedule.id=:id",AwayMarker.class)
                .setParameter("id",id).getResultList().stream().findFirst();
        if(enabled && marker.isEmpty()) em.persist(new AwayMarker(schedule));
        if(!enabled) marker.ifPresent(em::remove);
    }

    @org.springframework.context.event.EventListener
    public void repeated(com.planner.calendar.ScheduleRepeated event) {
        if(em.createQuery("select count(a) from AwayMarker a where a.schedule.id=:id",Long.class)
                .setParameter("id",event.sourceId()).getSingleResult()>0) em.persist(new AwayMarker(event.copy()));
    }

    public void invite(long user,Long teamId,long id,List<Long> users) {
        checkSelection(users,user);
        var me=membership(user,teamId,true);
        var event=schedules.findByIdAndUserIdForUpdate(id,user).orElseThrow(CollabService::missing);
        var guests=targets(me,users);
        // 두 팀에 함께 있는 사람을 같은 일정에 두 번 초대하지 않도록 팀원 번호가 아니라 회원 번호로 비교한다.
        var invited=em.createQuery("select i.guest.userId from MeetingInvite i where i.schedule.id=:id",Long.class)
                .setParameter("id",id).setMaxResults(MEMBER_LIMIT+1).getResultList();
        var fresh=guests.stream().filter(g->!invited.contains(g.getUserId())).toList();
        if(invited.size()+fresh.size()>MEMBER_LIMIT) throw bad("한 일정에 최대 12명을 초대할 수 있어요.");
        if(fresh.isEmpty()) return;
        String notice=em.find(User.class,user).getNickname()+"님이 일정에 초대했어요. 일정 도구 > 팀 약속·부재중에서 답해 주세요.";
        var now=LocalDateTime.now(clock);
        fresh.forEach(g->{
            em.persist(new MeetingInvite(event,me,g));
            notifications.save(new Notification(g.getUserId(),id,notice,now));
        });
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public List<Received> inbox(long user,long before) {
        return em.createQuery("""
                select i.id,u.nickname,s.scheduleDate,s.startTime,s.endDate,s.endTime,i.reply,s.allDay from MeetingInvite i
                join i.schedule s join i.guest g join i.host h join User u on u.id=h.userId
                where g.userId=:user and h.teamId=g.teamId and h.userId=s.userId and i.id<:before order by i.id desc
                """,Received.class).setParameter("user",user).setParameter("before",before).setMaxResults(PAGE).getResultList();
    }

    public void cancel(long user,long id,long guestUserId) {
        schedules.findByIdAndUserId(id,user).orElseThrow(CollabService::missing);
        var invitation=em.createQuery("select i from MeetingInvite i where i.schedule.id=:id and i.guest.userId=:guest",MeetingInvite.class)
                .setParameter("id",id).setParameter("guest",guestUserId).getResultList().stream().findFirst().orElseThrow(CollabService::missing);
        lockTeamOf(invitation);
        schedules.findByIdAndUserIdForUpdate(id,user).orElseThrow(CollabService::missing);
        em.remove(invitation);
        notifications.deleteByUserIdAndScheduleId(guestUserId,id);
    }

    @EventListener
    public void askAgain(ScheduleTimeChanged change) {
        em.createQuery("update MeetingInvite i set i.reply='PENDING' where i.schedule.id=:id")
                .setParameter("id",change.scheduleId()).executeUpdate();
    }

    // 참석을 수락해도 주최자의 일정 제목과 메모는 공개하지 않는다.
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public List<Meeting> meetings(long user,YearMonth month) {
        // 월 경계에 걸친 주를 표시하려면 앞뒤 달의 모임도 필요하다.
        LocalDate first=month.atDay(1).minusDays(7), last=month.atEndOfMonth().plusDays(7);
        return em.createQuery("""
                select i.id,u.nickname,s.scheduleDate,s.startTime,s.endDate,s.endTime,s.allDay from MeetingInvite i
                join i.schedule s join i.guest g join i.host h join User u on u.id=h.userId
                where g.userId=:user and h.teamId=g.teamId and h.userId=s.userId and i.reply='ACCEPTED'
                and s.scheduleDate between :earliest and :last
                and (s.scheduleDate>=:first or s.endDate>=:first or (s.scheduleDate=:previous and s.endDate is null and s.endTime<s.startTime))
                order by s.scheduleDate,s.startTime,i.id
                """,Meeting.class).setParameter("user",user).setParameter("earliest",first.minusDays(Schedule.MAX_RANGE_DAYS-1))
                .setParameter("first",first).setParameter("previous",first.minusDays(1)).setParameter("last",last)
                .setMaxResults(ROW_LIMIT).getResultList();
    }

    public void reply(long user,long id,String reply,Seen seen) {
        if(reply==null || !Set.of("ACCEPTED","DECLINED","TENTATIVE").contains(reply)) throw bad("참석 여부를 선택해 주세요.");
        var invitation=em.createQuery("""
                select i from MeetingInvite i join i.schedule s join i.host h join i.guest g
                where i.id=:id and g.userId=:user and h.teamId=g.teamId and h.userId=s.userId
                """,MeetingInvite.class).setParameter("id",id).setParameter("user",user)
                .getResultList().stream().findFirst().orElseThrow(CollabService::missing);
        lockTeamOf(invitation);
        // 시간이 바뀌면 초대가 다시 대기 상태가 되므로 일정 잠금을 얻은 뒤 초대도 다시 읽는다.
        var schedule=schedules.findByIdAndUserIdForUpdate(invitation.schedule.getId(),invitation.host.getUserId())
                .orElseThrow(CollabService::missing);
        em.refresh(invitation);
        if (seen != null && !seen.equals(new Seen(schedule.getScheduleDate(), schedule.getStartTime(),
                schedule.getEndDate(), schedule.getEndTime(), seen.allDay() == null ? null : schedule.isAllDay())))
            throw new RuleException(HttpStatus.CONFLICT,"일정 시간이 바뀌었어요. 새 시간을 확인한 뒤 다시 답해 주세요.");
        invitation.reply=reply;
    }

    // 팀원의 비공개 일정과 다른 팀에만 보이는 일정은 드러나지 않게 빼고, 결과를 혼자 보는 조회자의 비공개 일정은 넣는다. 수락한 모임 초대는 참석자가 이미 아는 약속이라 포함한다.
    private List<Busy> busy(TeamMember me,List<Long> users,MeetingWindow window,long skip) {
        String range="""
                and s.id<>:skip and s.scheduleDate between :earliest and :last
                and (s.scheduleDate>=:first or s.endDate>=:first or (s.scheduleDate=:previous and s.endDate is null and s.endTime<s.startTime))
                """;
        String select="select s.scheduleDate,s.startTime,s.endDate,s.endTime,s.allDay,";
        var out=new ArrayList<Busy>();
        for(String from : List.of(
                "case when a.id is null then false else true end from Schedule s join TeamMember m on m.userId=s.userId left join AwayMarker a on a.schedule.id=s.id where m.teamId=:team and m.userId in :users and (m.id=:me or ((s.privateToMe is null or s.privateToMe = false) and :team member of s.teamIds)) ",
                // 모임 참석은 시간을 차지하지만 참석자의 부재를 뜻하지 않는다.
                "false from MeetingInvite i join i.schedule s join i.guest m join i.host h where i.reply='ACCEPTED' and h.teamId=m.teamId and h.userId=s.userId and (m.teamId=:team or m.userId=:viewer) and m.userId in :users ")) {
            var first=window.start().toLocalDate();
            var query=em.createQuery(select+from+range,Object[].class);
            if(from.contains(":me ")) query.setParameter("me",me.getId());
            else query.setParameter("viewer",me.getUserId());
            var rows=query.setParameter("team",me.getTeamId()).setParameter("users",users)
                    .setParameter("skip",skip).setParameter("earliest",first.minusDays(Schedule.MAX_RANGE_DAYS-1))
                    .setParameter("first",first).setParameter("previous",first.minusDays(1))
                    .setParameter("last",window.end().minusNanos(1).toLocalDate()).setMaxResults(ROW_LIMIT+1).getResultList();
            if(rows.size()>ROW_LIMIT) throw bad("일정이 많습니다. 더 적은 인원 또는 짧은 일정으로 확인해 주세요.");
            for(var row:rows) {
                var w=MeetingWindow.of((LocalDate)row[0],(LocalTime)row[1],(LocalDate)row[2],(LocalTime)row[3],
                        Schedule.resolveAllDay((Boolean)row[4], (LocalTime)row[1], (LocalTime)row[3]));
                if((Boolean)row[5] && row[3]==null) w=w.untilMidnight();
                if(window.overlaps(w)) out.add(new Busy(w,(Boolean)row[5]));
            }
        }
        return out;
    }

    private List<Long> selected(TeamMember me,List<Long> ids) {
        targets(me,ids); var selected=new ArrayList<>(ids); selected.add(me.getUserId()); return selected;
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public List<Slot> slots(long user,Long teamId,List<Long> ids,LocalDate day) {
        if(day==null) throw bad("날짜를 확인해 주세요.");
        var me=membership(user,teamId,false);
        var window=new MeetingWindow(day.atTime(9,0),day.atTime(18,0));
        var busy=busy(me,selected(me,ids),window,-1);
        var slots=new ArrayList<Slot>();
        for(var t=window.start();t.isBefore(window.end());t=t.plusMinutes(30)) {
            var slot=new MeetingWindow(t,t.plusMinutes(30));
            if(busy.stream().noneMatch(b->slot.overlaps(b.window()))) slots.add(new Slot(t,slot.end()));
        }
        return slots;
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Check check(long user,Long teamId,long id,List<Long> ids) {
        var me=membership(user,teamId,false);
        var s=schedules.findByIdAndUserId(id,user).orElseThrow(CollabService::missing);
        var window = MeetingWindow.of(s.getScheduleDate(), s.getStartTime(), s.getEndDate(), s.getEndTime(), s.isAllDay());
        var busy = busy(me, selected(me, ids), window, id);
        return new Check(!busy.isEmpty(),busy.stream().anyMatch(Busy::away));
    }
}
