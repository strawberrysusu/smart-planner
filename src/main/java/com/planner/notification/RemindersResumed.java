package com.planner.notification;

import java.time.LocalDateTime;

/** Published synchronously inside the transaction that restores the original schedule. */
public record RemindersResumed(long scheduleId, LocalDateTime at) {}
