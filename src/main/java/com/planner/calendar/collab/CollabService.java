// ====================================================================================
// 이 파일 한눈에 보기: CollabService.java
// ====================================================================================
// [한마디로]
// 팀 일정 도구의 주방이에요. 식당에 함께 올 사람을 확인하고, 다 같이 비는 시간을 찾고,
// 초대에 답을 남겨요. 다른 사람의 예약 사유까지 알려 주지 않아도 시간은 맞출 수 있어요.
//
// [사이트에서 언제 실행되나요]
// 팀원 목록(members), 받은 초대(inbox), 내 일정의 초대 현황(owner), 부재중 표시(away),
// 초대 보내기(invite)와 답하기(reply), 공통 시간 찾기(slots)와 충돌 확인(check)을 처리해요.
//
// [앞뒤로 이어지는 파일]
// TeamToolsPanel.tsx → CollabController → 이 파일 → 회원·일정 장부와 MeetingWindow(시간 비교).
// 빈 시간 찾기부터 읽는다면 아래쪽 slots → selected → busy → MeetingWindow.overlaps 순서가 좋아요.
// 예를 들어 동료가 09:15~09:45에 바쁘면 09:00~09:30과 09:30~10:00 두 칸을 모두 빼요.
//
// [이 파일에 나오는 낯선 말]
// - 회원 번호는 사람을, 팀 가입 번호는 그 사람이 그 팀에 들어온 한 번의 기록을 가리켜요.
//   탈퇴했다 다시 들어오면 가입 번호가 달라서 예전에 받은 초대와 구분할 수 있어요.
// - 트랜잭션은 장부에서 여러 번 읽고 쓰는 일을 한 묶음으로 처리해요. 여기서 규칙 예외가 나가면 쓰던 내용이 취소돼요.
// - 잠금은 같은 장부 줄을 바꾸려는 다른 요청이 차례를 기다리게 해요. 초대 도중 팀원이 나가는 경우도 고려해요.
// - 조회 문장의 select 는 읽을 항목, from 은 대상, join 은 관련된 기록 연결, where 는 조건이에요.
//
// 프로그램 전체의 큰 그림은 SmartPlannerApplication.java 맨 위에 있어요.
// ====================================================================================

// collab 은 팀원과 일정을 맞추는 코드를 모아 둔 묶음이에요.
package com.planner.calendar.collab;

// java.time 은 날짜·시간, java.util 은 목록처럼 여러 값을 다루는 도구를 제공해요.
import java.time.*;
import java.util.*;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
// Schedule 은 일정 한 건, TeamMember 는 팀 가입 한 건이에요. Repository 는 장부를 다루는 창고 담당이에요.
import com.planner.calendar.Schedule;
import com.planner.calendar.ScheduleRepository;
import com.planner.calendar.ScheduleTimeChanged;
import com.planner.common.RuleException;
import com.planner.team.TeamMember;
import com.planner.team.TeamRepository;
import jakarta.persistence.EntityManager;

// @Service 는 이 주방을 스프링이 준비해 두라는 표시예요. 기본 READ_COMMITTED 는 다른 작업이
// 아직 확정하지 않은 변경을 읽지 않아요. 읽기만 하는 메서드에는 아래에서 별도 설정을 써요.
@Service
@Transactional(isolation=Isolation.READ_COMMITTED)
public class CollabService {
    // 고를 수 있는 다른 팀원은 12명, 한 페이지는 30건, 바쁜 시간 조회 한 번에는 1,500줄까지예요.
    static final int MEMBER_LIMIT=12, PAGE=30, ROW_LIMIT=1500;
    // record 는 여러 칸을 한데 모아요. Member 는 선택할 팀원, Guest 는 초대받은 사람의 답까지 담아요.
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
    // OwnerView 는 일정 주인이 보는 부재중 여부와 손님 목록이에요.
    public record OwnerView(boolean away,List<Guest> guests) {}
    // Check 의 두 칸은 다른 일정과 겹치는지, 그중 부재중도 있는지를 각각 알려 줘요.
    public record Check(boolean conflict,boolean awayConflict) {}
    // Slot 은 가능한 시간 한 칸, Busy 는 검사용으로만 쓰는 바쁜 시간 한 구간과 부재중 표시예요.
    public record Slot(LocalDateTime start, LocalDateTime end) {}
    record Busy(MeetingWindow window, boolean away) {}
    // em 은 장부에서 필요한 칸만 직접 찾아올 때도 쓰는 도구예요. 일정과 팀 전용 창고 담당도 따로 써요.
    private final EntityManager em;
    private final ScheduleRepository schedules;
    private final TeamRepository teams;
    // 생성자로 받은 도구를 this 로 시작하는 이 객체의 칸에 보관해요.
    public CollabService(EntityManager em,ScheduleRepository schedules,TeamRepository teams) {
        this.em=em; this.schedules=schedules; this.teams=teams;
    }

    // missing 은 내 것이 아니거나 지금 찾지 못하는 대상에 같은 404를, bad 는 잘못된 입력에 400과 이유를 준비해요.
    static RuleException missing() { return new RuleException(HttpStatus.NOT_FOUND,"대상을 찾을 수 없습니다."); }
    static RuleException bad(String text) { return new RuleException(HttpStatus.BAD_REQUEST,text); }

    // 쓰기 요청은 가입·탈퇴와 같은 팀 행을 잠근 뒤 소속을 다시 확인한다.
    // membership 은 로그인한 회원이 지금 속한 팀의 가입 기록을 찾아요. lock 은 변경 전에 잠글지 정하는 값이에요.
    // Look up team through the signed-in user. TeamService.leave/join use the same team row lock.
    private TeamMember membership(long user,boolean lock) {
        // :u 는 회원 번호를 채울 자리예요. setParameter 로 값을 넣고 getResultList 로 해당 팀 번호 목록을 읽어요.
        var ids=em.createQuery("select m.teamId from TeamMember m where m.userId=:u",Long.class)
                .setParameter("u",user).getResultList();
        // 가입 기록이 하나도 없으면 throw 로 문제를 알려요. 변경할 때는 팀 가입·탈퇴에서도 쓰는 팀 줄을 잠가요.
        if(ids.isEmpty()) throw missing();
        if(lock) teams.findByIdForUpdate(ids.get(0)).orElseThrow(CollabService::missing);
        // 기다리는 사이 탈퇴했을 수 있어 다시 확인해요. findFirst 로 첫 건을 찾고 없으면 orElseThrow 로 멈춰요.
        return em.createQuery("from TeamMember m where m.teamId=:t and m.userId=:u",TeamMember.class)
                .setParameter("t",ids.get(0)).setParameter("u",user).getResultList().stream().findFirst().orElseThrow(CollabService::missing);
    }

    // checkSelection 은 고른 번호 목록의 모양을 살펴봐요. 다른 팀원을 한 명 이상, 열두 명까지 선택할 수 있어요.
    private static void checkSelection(List<Long> users,long me) {
        // anyMatch 는 하나라도 해당하는지 물어요. 빈 값, 0 이하의 번호, 내 번호가 들어 있으면 거절해요.
        if(users==null || users.isEmpty() || users.size()>MEMBER_LIMIT || users.stream().anyMatch(x->x==null||x<=0||x==me)
                // HashSet 은 같은 번호를 한 번만 담아요. [2,2,3]을 담으면 두 개만 남으니 원래 개수와 비교해 중복을 알아내요.
                || new HashSet<>(users).size()!=users.size()) throw bad("다른 팀원을 1~12명 선택해 주세요.");
    }

    // targets 는 선택한 사람이 정말 같은 팀인지 장부의 가입 기록으로 확인해요.
    private List<TeamMember> targets(TeamMember me,List<Long> users) {
        checkSelection(users,me.getUserId());
        // 내 팀 번호와 선택한 회원 번호를 둘 다 만족하는 줄만 가져와요.
        var rows=em.createQuery("from TeamMember m where m.teamId=:t and m.userId in :users",TeamMember.class)
                .setParameter("t",me.getTeamId()).setParameter("users",users).getResultList();
        // 두 사람을 골랐는데 한 줄만 나오면 모두 같은 팀임을 확인할 수 없으니 일부만 처리하지 않고 멈춰요.
        if(rows.size()!=users.size()) throw missing();
        return rows;
    }

    // members 는 다른 팀원의 번호와 이름만 한 페이지씩 읽어요. readOnly 는 읽기 전용,
    // REPEATABLE_READ 는 이 작업 도중 같은 자료를 다시 읽을 때 앞에서 본 상태를 유지하기 위한 설정이에요.
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public List<Member> members(long user,long after) {
        // 큰따옴표 세 개 사이가 한 문장이에요. 내 가입 기록 me 와 같은 팀의 other 를 연결하고 User 에서 별명을 읽어요.
        // 내 번호는 빼고 after 보다 큰 번호를 작은 순서로 최대 30명 가져와요.
        return em.createQuery("""
                select other.userId,u.nickname from TeamMember me join TeamMember other on other.teamId=me.teamId
                join User u on u.id=other.userId where me.userId=:user and other.userId<>:user and other.userId>:after
                order by other.userId
                """,Member.class).setParameter("user",user).setParameter("after",after).setMaxResults(PAGE).getResultList();
    }

    // owner 는 주인에게 자기 일정의 부재중 여부와 초대 응답을 함께 보여 줘요.
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public OwnerView owner(long user,long id) {
        // 내 일정이 맞는지 먼저 검사해요. 남의 일정이면 표시나 초대 현황을 읽기 전에 멈춰요.
        schedules.findByIdAndUserId(id,user).orElseThrow(CollabService::missing);
        // 부재중 표시(AwayMarker)가 몇 개인지 세어 0보다 크면 켜져 있다고 봐요.
        var away=em.createQuery("select count(a) from AwayMarker a where a.schedule.id=:id",Long.class)
                .setParameter("id",id).getSingleResult()>0;
        // 내가 보낸 초대에서 여전히 같은 팀인 사람의 번호, 별명, 참석 여부를 읽어요.
        var guests=em.createQuery("""
                select g.userId,u.nickname,i.reply from MeetingInvite i join i.guest g join i.host h join User u on u.id=g.userId
                where h.userId=:user and i.schedule.id=:id and h.teamId=g.teamId order by g.userId
                """,Guest.class).setParameter("user",user).setParameter("id",id).setMaxResults(MEMBER_LIMIT).getResultList();
        // new 로 두 결과를 담은 OwnerView 한 개를 만들어 돌려줘요.
        return new OwnerView(away,guests);
    }

    // away 는 내 일정에 부재중 표시를 붙이거나 떼요. 일정 자체의 공개 설정은 바꾸지 않아요.
    public void away(long user,long id,boolean enabled) {
        // 같은 일정에 두 요청이 와도 표시가 두 개 생기지 않도록 먼저 일정 줄을 잠가요.
        Schedule schedule=schedules.findByIdAndUserIdForUpdate(id,user).orElseThrow(CollabService::missing);
        var marker=em.createQuery("from AwayMarker a where a.schedule.id=:id",AwayMarker.class)
                .setParameter("id",id).getResultList().stream().findFirst();
        // 켜려는데 아직 표시가 없을 때만 persist 로 새로 저장해요.
        if(enabled && marker.isEmpty()) em.persist(new AwayMarker(schedule));
        // 끄려는 경우 이미 있는 표시만 지워요. ifPresent 는 찾는 값이 있을 때만 remove 를 실행해요.
        if(!enabled) marker.ifPresent(em::remove);
    }

    @org.springframework.context.event.EventListener
    public void repeated(com.planner.calendar.ScheduleRepeated event) {
        if(em.createQuery("select count(a) from AwayMarker a where a.schedule.id=:id",Long.class)
                .setParameter("id",event.sourceId()).getSingleResult()>0) em.persist(new AwayMarker(event.copy()));
    }

    // invite 는 선택한 팀원에게 내 일정의 초대를 보내요. 이미 보낸 사람의 답은 지우지 않아요.
    public void invite(long user,long id,List<Long> users) {
        // 1단계. 선택을 검사하고 팀과 내 일정을 차례로 잠근 다음 초대할 사람들의 가입 자격을 확인해요.
        checkSelection(users,user);
        var me=membership(user,true);
        var event=schedules.findByIdAndUserIdForUpdate(id,user).orElseThrow(CollabService::missing);
        var guests=targets(me,users);
        // 2단계. 이미 초대받은 사람의 가입 번호들을 읽어요. 한도 초과를 확인할 수 있도록 최대 13건만 보아요.
        var invited=em.createQuery("select i.guest.id from MeetingInvite i where i.schedule.id=:id",Long.class)
                .setParameter("id",id).setMaxResults(MEMBER_LIMIT+1).getResultList();
        // 3단계. filter 는 조건에 맞는 값만 남겨요. 기존 초대에 없는 가입 번호만 fresh 목록에 모아요.
        var fresh=guests.stream().filter(g->!invited.contains(g.getId())).toList();
        // 예를 들어 이미 11명이고 이번에 2명을 선택했어도 한 명은 이미 초대했다면 총 12명이라 가능해요.
        if(invited.size()+fresh.size()>MEMBER_LIMIT) throw bad("한 일정에 최대 12명을 초대할 수 있어요.");
        fresh.forEach(g->em.persist(new MeetingInvite(event,me,g)));
    }

    // inbox 는 내가 받은 초대를 보여 줘요. before 보다 작은 초대 번호 중 큰 것부터 최대 30건을 읽어요.
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public List<Received> inbox(long user,long before) {
        // 초대받은 사람이 나인지, 보낸 사람과 여전히 한 팀인지, 그 사람이 해당 일정의 주인인지 함께 확인해요.
        return em.createQuery("""
                select i.id,u.nickname,s.scheduleDate,s.startTime,s.endDate,s.endTime,i.reply,s.allDay from MeetingInvite i
                join i.schedule s join i.guest g join i.host h join User u on u.id=h.userId
                where g.userId=:user and h.teamId=g.teamId and h.userId=s.userId and i.id<:before order by i.id desc
                """,Received.class).setParameter("user",user).setParameter("before",before).setMaxResults(PAGE).getResultList();
    }

    public void cancel(long user,long id,long guestUserId) {
        membership(user,true);
        schedules.findByIdAndUserIdForUpdate(id,user).orElseThrow(CollabService::missing);
        var invitation=em.createQuery("select i from MeetingInvite i where i.schedule.id=:id and i.guest.userId=:guest",MeetingInvite.class)
                .setParameter("id",id).setParameter("guest",guestUserId).getResultList().stream().findFirst().orElseThrow(CollabService::missing);
        em.remove(invitation);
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
        // 팀 가입 상태가 바뀌지 않게 잠가요. 내가 지금 받은 초대인지 현재 가입 번호까지 대조해요.
        var me=membership(user,true);
        var invitation=em.createQuery("""
                select i from MeetingInvite i join i.schedule s join i.host h
                where i.id=:id and i.guest.id=:guest and h.teamId=:team and h.userId=s.userId
                """,MeetingInvite.class).setParameter("id",id).setParameter("guest",me.getId())
                .setParameter("team",me.getTeamId()).getResultList().stream().findFirst().orElseThrow(CollabService::missing);
        // 시간이 바뀌면 초대가 다시 대기 상태가 되므로 일정 잠금을 얻은 뒤 초대도 다시 읽는다.
        var schedule=schedules.findByIdAndUserIdForUpdate(invitation.schedule.getId(),invitation.host.getUserId())
                .orElseThrow(CollabService::missing);
        em.refresh(invitation);
        if (seen != null && !seen.equals(new Seen(schedule.getScheduleDate(), schedule.getStartTime(),
                schedule.getEndDate(), schedule.getEndTime(), seen.allDay() == null ? null : schedule.isAllDay())))
            throw new RuleException(HttpStatus.CONFLICT,"일정 시간이 바뀌었어요. 새 시간을 확인한 뒤 다시 답해 주세요.");
        // 장부와 연결된 초대 객체의 값을 바꿔요. 작업을 마칠 때 JPA 가 변경을 감지해 장부에 반영해요.
        invitation.reply=reply;
    }

    // 비공개 일정도 충돌 검사에 포함하되 시간과 부재 여부만 조회한다.
    // busy 는 나와 선택한 팀원들의 바쁜 구간만 모아요. window 는 확인할 시간대이고 skip 은 검사에서 뺄 일정 번호예요.
    // 예를 들어 이미 만든 회의의 충돌을 검사할 때 그 회의 자신까지 비교하면 항상 겹친다는 답이 나와요.
    // A one-day search or the owner's existing event window, selected people only. No titles/materialized Schedule entities.
    private List<Busy> busy(long team,List<Long> users,MeetingWindow window,long skip) {
        // 1단계. 찾아볼 날짜를 좁혀요. 며칠 전부터 이어지거나 전날 밤에 시작해 자정을 넘긴 일정도 후보에 넣어요.
        String range="""
                and s.id<>:skip and s.scheduleDate between :earliest and :last
                and (s.scheduleDate>=:first or s.endDate>=:first or (s.scheduleDate=:previous and s.endDate is null and s.endTime<s.startTime))
                """;
        String select="select s.scheduleDate,s.startTime,s.endDate,s.endTime,s.allDay,";
        var out=new ArrayList<Busy>();
        // 2단계. 아래 두 조회를 차례로 해요. 첫째는 각자 가진 일정이에요. 부재중 표시가 없으면 false 예요.
        for(String from : List.of(
                "case when a.id is null then false else true end from Schedule s join TeamMember m on m.userId=s.userId left join AwayMarker a on a.schedule.id=s.id where m.teamId=:team and m.userId in :users ",
                // 모임 참석은 시간을 차지하지만 참석자의 부재를 뜻하지 않는다.
                // 둘째는 참석한다고 답한 초대예요. 참석자는 그 시간에 바쁘지만 주인의 부재중 표시를 이어받지는 않아요.
                // Attending a meeting is busy time, not evidence that the attendee is away.
                "false from MeetingInvite i join i.schedule s join i.guest m join i.host h where i.reply='ACCEPTED' and h.teamId=m.teamId and h.userId=s.userId and m.teamId=:team and m.userId in :users ")) {
            // 3단계. 조회 문장의 빈자리를 팀, 회원 목록, 제외할 일정과 날짜로 채워요.
            var first=window.start().toLocalDate();
            var rows=em.createQuery(select+from+range,Object[].class).setParameter("team",team).setParameter("users",users)
                    // 기간 일정의 길이 한도만큼 앞에서부터 찾아요. 끝 시점은 포함하지 않으므로 1나노초 전의 날짜를 마지막 날로 써요.
                    // 예를 들어 2일 00시에 끝나면 1일까지만 확인하면 돼요.
                    .setParameter("skip",skip).setParameter("earliest",first.minusDays(Schedule.MAX_RANGE_DAYS-1))
                    .setParameter("first",first).setParameter("previous",first.minusDays(1))
                    .setParameter("last",window.end().minusNanos(1).toLocalDate()).setMaxResults(ROW_LIMIT+1).getResultList();
            // 한 번의 조회에 1,500건을 넘기면 일부만 보고 "비어 있다"고 할 수 없어 더 적은 인원으로 다시 보라고 알려요.
            if(rows.size()>ROW_LIMIT) throw bad("일정이 많습니다. 더 적은 인원 또는 짧은 일정으로 확인해 주세요.");
            // 4단계. 한 줄씩 보면서 앞 네 칸을 시간 구간으로 바꿔요. 배열의 첫 칸은 0번이에요.
            for(var row:rows) {
                var w=MeetingWindow.of((LocalDate)row[0],(LocalTime)row[1],(LocalDate)row[2],(LocalTime)row[3],
                        Schedule.resolveAllDay((Boolean)row[4], (LocalTime)row[1], (LocalTime)row[3]));
                if((Boolean)row[5] && row[3]==null) w=w.untilMidnight();
                if(window.overlaps(w)) out.add(new Busy(w,(Boolean)row[5]));
            }
        }
        return out;
    }

    // selected 는 동료들이 같은 팀인지 확인한 다음 목록을 복사해 내 번호도 넣어요. 내 일정도 함께 비교해야 해요.
    private List<Long> selected(TeamMember me,List<Long> ids) {
        targets(me,ids); var selected=new ArrayList<>(ids); selected.add(me.getUserId()); return selected;
    }

    // slots 는 선택한 날 오전 9시부터 오후 6시 사이, 모두 비어 있는 30분 칸을 찾아요.
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public List<Slot> slots(long user,List<Long> ids,LocalDate day) {
        // 날짜가 올바른지 확인하고 현재 팀을 찾아요. 이번엔 조회만 해서 변경용 잠금을 요청하지 않아요.
        if(day==null) throw bad("날짜를 확인해 주세요.");
        var me=membership(user,false);
        var window=new MeetingWindow(day.atTime(9,0),day.atTime(18,0));
        // 제외할 일정이 없어 실제 번호로 쓰지 않는 -1을 줘요. 동료들과 내 바쁜 시간을 모두 모아요.
        var busy=busy(me.getTeamId(),selected(me,ids),window,-1);
        var slots=new ArrayList<Slot>();
        // t 를 09:00부터 30분씩 늘려 17:30까지 반복해요. 마지막 칸은 17:30~18:00이에요.
        for(var t=window.start();t.isBefore(window.end());t=t.plusMinutes(30)) {
            var slot=new MeetingWindow(t,t.plusMinutes(30));
            // noneMatch 는 단 하나도 겹치지 않아야 참이에요. 09:30에 끝난 일정은 09:30에 시작하는 칸을 막지 않아요.
            if(busy.stream().noneMatch(b->slot.overlaps(b.window()))) slots.add(new Slot(t,slot.end()));
        }
        return slots;
    }

    // check 는 내가 이미 저장한 일정이 다른 일정과 겹치는지 확인해요. 초대 자체는 invite 가 따로 처리해요.
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Check check(long user,long id,List<Long> ids) {
        // 내가 속한 팀과 내 일정을 찾고, 그 일정의 시간대를 기준으로 다른 바쁜 구간을 구해요.
        var me=membership(user,false);
        var s=schedules.findByIdAndUserId(id,user).orElseThrow(CollabService::missing);
        var window = MeetingWindow.of(s.getScheduleDate(), s.getStartTime(), s.getEndDate(), s.getEndTime(), s.isAllDay());
        var busy = busy(me.getTeamId(), selected(me, ids), window, id);
        // 겹치는 게 하나라도 있으면 첫 칸은 참, 그중 부재중이 하나라도 있으면 둘째 칸도 참이에요.
        // 누가 무슨 일정으로 바쁜지 적은 목록은 화면에 보내지 않아요.
        return new Check(!busy.isEmpty(),busy.stream().anyMatch(Busy::away));
    }
}
