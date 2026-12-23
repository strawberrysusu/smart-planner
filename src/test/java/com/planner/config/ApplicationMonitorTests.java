package com.planner.config;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import com.planner.notification.ReminderJob;
import com.planner.notification.ReminderService;
import com.planner.notification.TaskReminderService;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.ScheduledMethodRunnable;

@ExtendWith(OutputCaptureExtension.class)
class ApplicationMonitorTests {
    private final HikariDataSource source = mock(HikariDataSource.class);
    private final ApplicationMonitor monitor = new ApplicationMonitor(source);

    @Test
    void countsOnlyApiAndResetsAfterReport(CapturedOutput output) throws Exception {
        for (int status : new int[]{200, 404, 503}) {
            var response = new MockHttpServletResponse();
            response.setStatus(status);
            monitor.doFilter(new MockHttpServletRequest("GET", "/api/private-path"), response, (req, res) -> {});
        }
        monitor.doFilter(new MockHttpServletRequest("GET", "/"), new MockHttpServletResponse(), (req, res) -> {});
        assertThatThrownBy(() -> monitor.doFilter(new MockHttpServletRequest("GET", "/api/test"),
                new MockHttpServletResponse(), (req, res) -> { throw new IllegalStateException("private-message"); }))
                .isInstanceOf(IllegalStateException.class);
        var pool = mock(HikariPoolMXBean.class);
        when(source.getHikariPoolMXBean()).thenReturn(pool);
        when(pool.getThreadsAwaitingConnection()).thenReturn(2);
        monitor.report();
        assertThat(output.getAll()).contains("requests=4 errors4xx=1 errors5xx=2 avg_ms=", "max_ms=",
                "db active=", "waiting=2").doesNotContain("private-path", "private-message");
        assertThat(monitor.drain()).isEqualTo("requests=0 errors4xx=0 errors5xx=0 avg_ms=0 max_ms=0");
        verify(source, never()).getConnection();
    }

    public void failJob() {
        throw new IllegalStateException("private-message");
    }

    @Test
    void observesSchedulerWithoutSwallowingFailure(CapturedOutput output) throws Exception {
        var registrar = new ScheduledTaskRegistrar();
        monitor.configureTasks(registrar);
        var task = new ScheduledMethodRunnable(this, getClass().getMethod("failJob"), null,
                registrar::getObservationRegistry);
        assertThatThrownBy(task::run).isInstanceOf(IllegalStateException.class);
        assertThat(output.getAll()).contains("job_failure job=ApplicationMonitorTests.failJob type=IllegalStateException")
                .doesNotContain("private-message");
    }

    @Test
    void reportsBothReminderFailuresIndependently(CapturedOutput output) {
        var schedules = mock(ReminderService.class);
        var tasks = mock(TaskReminderService.class);
        doThrow(new IllegalStateException()).when(schedules).sendDueReminders(any());
        doThrow(new IllegalStateException()).when(tasks).sendDueTaskReminders(any());
        new ReminderJob(schedules, tasks, Clock.systemUTC(), mock(com.planner.notification.DailySummaryService.class)).run();
        assertThat(output.getAll()).contains("job_failure job=ReminderJob.schedule", "job_failure job=ReminderJob.task");
    }
}
