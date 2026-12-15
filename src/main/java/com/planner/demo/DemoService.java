package com.planner.demo;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.calendar.DateTexts;
import com.planner.common.RuleException;

import jakarta.persistence.EntityManager;

@Service
public class DemoService {
    private static final int CURRENT_USER = 1;
    private static final int LIMIT = 12;
    private static final List<String> TITLES = List.of("팀 회의", "발표 연습", "자료 조사", "코드 리뷰");

    // 시연 키는 서버에만 보관한다. 계정 번호나 로그인 세션 ID를 키로 쓰지 않는다.
    record Room(String key, LocalDate today, Instant expiresAt) {}
    record Add(String title, String date, String time) {}
    record User(int id, String nickname) {}
    record Team(int id, String name) {}
    record Member(int teamId, int userId) {}
    record Schedule(int id, int userId, String title, String date, String time) {}
    record Board(List<User> users, List<Team> teams, List<Member> teamMembers,
            List<Schedule> schedules, int currentUserId, List<String> titleOptions, int limit) {}

    private final EntityManager db;
    private final Clock clock;

    public DemoService(EntityManager db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Board read(Room room) {
        // 앞 두 일정과 회원·팀은 고정 예시다. 방문만으로 DB에 행이 생기지 않는다.
        List<Schedule> schedules = new ArrayList<>();
        schedules.add(new Schedule(1, 1, "팀 회의", room.today().toString(), "10:00"));
        schedules.add(new Schedule(2, 2, "발표 연습", room.today().plusDays(1).toString(), "14:00"));
        var rows = db.createQuery("select s from DemoSchedule s where s.pk.sessionKey = :key order by s.pk.id",
                        DemoSchedule.class)
                .setParameter("key", room.key())
                .getResultList();
        for (DemoSchedule row : rows) {
            schedules.add(new Schedule(row.pk.id(), row.userId, row.title, row.date.toString(), DateTexts.formatTime(row.time)));
        }
        return new Board(List.of(new User(1, "하늘"), new User(2, "여름")),
                List.of(new Team(1, "플래너 연구팀")), List.of(new Member(1, 1), new Member(1, 2)),
                schedules, CURRENT_USER, TITLES, LIMIT);
    }

    @Transactional
    public Board add(Room room, Add input) {
        if (input == null || input.title() == null || !TITLES.contains(input.title())) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "목록에서 시연할 일정 제목을 선택해 주세요.");
        }
        LocalDate date = DateTexts.parseDate(input.date());
        LocalTime time = DateTexts.parseTime(input.time());
        if (date == null || !date.toString().equals(input.date()) || time == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "일정 날짜와 시간을 확인해 주세요.");
        }
        int next = read(room).schedules().size() + 1;
        if (next > LIMIT) {
            throw new RuleException(HttpStatus.CONFLICT, "시연 일정이 가득 찼어요. 초기화한 뒤 추가해 주세요.");
        }
        db.persist(new DemoSchedule(new DemoSchedule.Key(room.key(), next), CURRENT_USER, input.title(),
                date, time, room.expiresAt()));
        return read(room);
    }

    @Transactional
    public Board reset(Room room) {
        db.createQuery("delete from DemoSchedule s where s.pk.sessionKey = :key")
                .setParameter("key", room.key()).executeUpdate();
        return read(room);
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void purgeExpired() {
        db.createQuery("delete from DemoSchedule s where s.expiresAt <= :now")
                .setParameter("now", clock.instant()).executeUpdate();
    }
}
