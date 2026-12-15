package com.planner.demo;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.planner.auth.MessageResponse;
import com.planner.common.AttemptLimiter;
import com.planner.common.RuleException;
import com.planner.common.TooManyAttempts;
import com.planner.demo.DemoService.Room;

import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectReader;
import tools.jackson.databind.json.JsonMapper;

@RestController
@RequestMapping("/api/demo")
public class DemoController {
    private static final String ROOM = DemoController.class.getName() + ".room";
    private static final Duration LIFETIME = Duration.ofMinutes(30);
    private static final int MAX_BODY = 1024;

    private final DemoService demo;
    private final Clock clock;
    private final ObjectReader reader;
    private final AttemptLimiter reads;
    private final AttemptLimiter writes;

    public DemoController(DemoService demo, Clock clock, JsonMapper mapper) {
        this.demo = demo;
        this.clock = clock;
        reader = mapper.readerFor(DemoService.Add.class)
                .with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
        reads = new AttemptLimiter(clock, 120, Duration.ofMinutes(1));
        writes = new AttemptLimiter(clock, 60, Duration.ofMinutes(1));
    }

    @GetMapping
    public ResponseEntity<?> read(HttpServletRequest request) {
        Duration wait = reads.checkAndCount(request.getRemoteAddr());
        if (wait != null) return TooManyAttempts.answer(wait, "시연 조회 요청이 너무 많습니다.");
        Room room = room(request, true);
        synchronized (room) {
            return ResponseEntity.ok(demo.read(room));
        }
    }

    @PostMapping(value = "/schedules", consumes = "application/json")
    public ResponseEntity<?> add(HttpServletRequest request) throws IOException {
        Duration wait = writes.checkAndCount(request.getRemoteAddr());
        if (wait != null) return TooManyAttempts.answer(wait, "시연 변경 요청이 너무 많습니다.");
        byte[] body = request.getInputStream().readNBytes(MAX_BODY + 1);
        if (body.length > MAX_BODY) {
            throw new RuleException(HttpStatus.PAYLOAD_TOO_LARGE, "시연 요청이 너무 큽니다.");
        }
        DemoService.Add input;
        try {
            input = reader.readValue(body);
        } catch (JacksonException ex) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "잘못된 시연 일정입니다.");
        }
        Room room = room(request, false);
        // 같은 시연을 여러 탭에서 변경해도 번호 부여와 트랜잭션 완료까지 순서를 지킨다.
        synchronized (room) {
            return ResponseEntity.status(HttpStatus.CREATED).body(demo.add(room, input));
        }
    }

    @DeleteMapping
    public ResponseEntity<?> reset(HttpServletRequest request) {
        Duration wait = writes.checkAndCount(request.getRemoteAddr());
        if (wait != null) return TooManyAttempts.answer(wait, "시연 변경 요청이 너무 많습니다.");
        Room room = room(request, false);
        synchronized (room) {
            return ResponseEntity.ok(demo.reset(room));
        }
    }

    // 새 시연은 조회할 때만 시작한다. 로그인 세션의 만료 설정과 인증 정보는 변경하지 않는다.
    private Room room(HttpServletRequest request, boolean create) {
        var session = request.getSession(create);
        if (session != null) {
            synchronized (session) {
                try {
                    Room current = (Room) session.getAttribute(ROOM);
                    var now = clock.instant();
                    if (current != null && now.isBefore(current.expiresAt())) return current;
                    if (create) {
                        Room fresh = new Room(UUID.randomUUID().toString(), LocalDate.ofInstant(now, clock.getZone()),
                                now.plus(LIFETIME));
                        session.setAttribute(ROOM, fresh);
                        return fresh;
                    }
                } catch (IllegalStateException expired) {
                    // 다른 탭에서 로그아웃해 이미 세션이 종료됐다.
                }
            }
        }
        throw new RuleException(HttpStatus.GONE, "시연 시간이 끝났어요. 새로고침해 다시 시작해 주세요.");
    }

    @ExceptionHandler(RuleException.class)
    ResponseEntity<?> error(RuleException ex) {
        return ResponseEntity.status(ex.getStatus()).body(new MessageResponse(ex.getMessage()));
    }
}
