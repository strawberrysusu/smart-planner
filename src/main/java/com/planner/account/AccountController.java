package com.planner.account;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.planner.account.AccountDeletionService.DeletionResult;
import com.planner.account.AccountResponses.AccountDeletionResponse;
import com.planner.auth.LoginSession;
import com.planner.auth.MessageResponse;
import com.planner.auth.PersistentLoginService;
import com.planner.common.InvalidField;
import com.planner.common.RuleException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/api/account")
public class AccountController {

    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT);

    private final AccountExportService exports;
    private final AccountDeletionService deletion;
    private final PersistentLoginService devices;
    private final Clock clock;

    public AccountController(AccountExportService exports, AccountDeletionService deletion,
            PersistentLoginService devices, Clock clock) {
        this.exports = exports;
        this.deletion = deletion;
        this.devices = devices;
        this.clock = clock;
    }

    @GetMapping("/export")
    public ResponseEntity<?> export(@RequestParam(required = false) String format, HttpServletRequest request) {
        String kind = format == null || format.isBlank() ? "json" : format.strip().toLowerCase(Locale.ROOT);
        if (!kind.equals("json") && !kind.equals("csv")) {
            throw new InvalidField("format", "내보내기 형식은 json 또는 csv여야 합니다.");
        }
        Long userId = LoginSession.getUserId(request);
        String stamp = LocalDateTime.now(clock).format(FILE_TIME);
        if (kind.equals("csv")) {
            byte[] archive = exports.exportCsvZip(userId);
            ContentDisposition disposition = ContentDisposition.attachment()
                    .filename("pentask-export-" + stamp + ".zip").build();
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType("application/zip"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                    .body(archive);
        }
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename("pentask-export-" + stamp + ".json").build();
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(exports.export(userId));
    }

    @DeleteMapping
    public ResponseEntity<?> delete(HttpServletRequest request, HttpServletResponse response) {
        return requestDeletion(LoginSession.getUserId(request), request, response);
    }

    @PostMapping({ "/deletion", "/delete" })
    public ResponseEntity<?> requestDeletion(HttpServletRequest request, HttpServletResponse response) {
        return requestDeletion(LoginSession.getUserId(request), request, response);
    }

    private ResponseEntity<?> requestDeletion(Long userId, HttpServletRequest request, HttpServletResponse response) {
        try {
            DeletionResult result = deletion.requestDeletion(userId);
            LoginSession.end(request.getSession(false));
            devices.writeCookie(request, response, null);
            return ResponseEntity.ok(new AccountDeletionResponse(result.status(), result.requestedAt().toString(),
                    result.scheduledFor().toString(), result.graceDays()));
        } catch (RuleException e) {
            return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
        }
    }

    @ExceptionHandler(RuleException.class)
    ResponseEntity<MessageResponse> failure(RuleException e) {
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }

}
