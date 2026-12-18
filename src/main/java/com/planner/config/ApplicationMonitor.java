package com.planner.config;

import java.io.IOException;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.scheduling.support.ScheduledTaskObservationContext;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class ApplicationMonitor extends OncePerRequestFilter implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(ApplicationMonitor.class);
    private final DataSource dataSource;
    private long requests, clientErrors, serverErrors, totalNanos, maxNanos;

    public ApplicationMonitor(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(request.getContextPath() + "/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        long start = System.nanoTime();
        int status = 500;
        try {
            chain.doFilter(request, response);
            status = response.getStatus();
        } finally {
            record(status, System.nanoTime() - start);
        }
    }

    private synchronized void record(int status, long nanos) {
        requests++;
        if (status >= 500) serverErrors++;
        else if (status >= 400) clientErrors++;
        totalNanos += nanos;
        maxNanos = Math.max(maxNanos, nanos);
    }

    synchronized String drain() {
        double average = requests == 0 ? 0 : (double) totalNanos / requests;
        String summary = "requests=" + requests + " errors4xx=" + clientErrors + " errors5xx=" + serverErrors
                + " avg_ms=" + Math.round(average / 1_000_000) + " max_ms=" + TimeUnit.NANOSECONDS.toMillis(maxNanos);
        requests = clientErrors = serverErrors = totalNanos = maxNanos = 0;
        return summary;
    }

    @Scheduled(fixedRate = 60000, initialDelay = 60000)
    public void report() {
        log.info("planner_monitor api {}", drain());
        if (dataSource instanceof HikariDataSource source && source.getHikariPoolMXBean() != null) {
            var pool = source.getHikariPoolMXBean();
            log.info("planner_monitor db active={} idle={} total={} max={} waiting={}",
                    pool.getActiveConnections(), pool.getIdleConnections(), pool.getTotalConnections(),
                    source.getMaximumPoolSize(), pool.getThreadsAwaitingConnection());
        } else {
            log.warn("planner_monitor db unavailable");
        }
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        var registry = registrar.getObservationRegistry();
        if (registry == null || registry == ObservationRegistry.NOOP) {
            registry = ObservationRegistry.create();
            registrar.setObservationRegistry(registry);
        }
        registry.observationConfig().observationHandler(new ObservationHandler<ScheduledTaskObservationContext>() {
            @Override
            public boolean supportsContext(Observation.Context context) {
                return context instanceof ScheduledTaskObservationContext;
            }

            @Override
            public void onError(ScheduledTaskObservationContext context) {
                var method = context.getMethod();
                jobFailed(method.getDeclaringClass().getSimpleName() + "." + method.getName(), context.getError());
            }
        });
    }

    public static void jobFailed(String job, Throwable failure) {
        log.warn("planner_monitor job_failure job={} type={}", job, failure.getClass().getSimpleName());
    }
}
