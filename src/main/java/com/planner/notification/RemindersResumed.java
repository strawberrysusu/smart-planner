package com.planner.notification;

import java.time.LocalDateTime;

public record RemindersResumed(long scheduleId, LocalDateTime at) {}
