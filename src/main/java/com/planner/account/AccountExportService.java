package com.planner.account;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.planner.account.AccountResponses.AccountExport;
import com.planner.account.AccountResponses.AccountView;
import com.planner.account.AccountResponses.DayLabelView;
import com.planner.account.AccountResponses.GoalView;
import com.planner.account.AccountResponses.LabelView;
import com.planner.account.AccountResponses.ScheduleView;
import com.planner.account.AccountResponses.SettingsView;
import com.planner.account.AccountResponses.TaskListView;
import com.planner.account.AccountResponses.TaskView;
import com.planner.calendar.Schedule;
import com.planner.common.RuleException;
import com.planner.goal.Goal;
import com.planner.goal.GoalRepository;
import com.planner.label.Label;
import com.planner.label.LabelRepository;
import com.planner.task.Task;
import com.planner.task.TaskList;
import com.planner.task.TaskListRepository;
import com.planner.task.TaskRepository;
import com.planner.user.User;
import com.planner.user.UserRepository;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class AccountExportService {

    private final UserRepository users;
    private final LabelRepository labels;
    private final TaskListRepository taskLists;
    private final TaskRepository tasks;
    private final GoalRepository goals;
    private final JdbcTemplate db;
    private final ObjectMapper json;
    private final Clock clock;

    public AccountExportService(UserRepository users, LabelRepository labels, TaskListRepository taskLists,
            TaskRepository tasks, GoalRepository goals, JdbcTemplate db, ObjectMapper json, Clock clock) {
        this.users = users;
        this.labels = labels;
        this.taskLists = taskLists;
        this.tasks = tasks;
        this.goals = goals;
        this.db = db;
        this.json = json;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AccountExport export(Long userId) {
        User user = users.findById(userId)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."));
        AccountView account = new AccountView(user.getId(), user.getEmail(), user.getNickname(),
                user.getSituation(), user.getUseType(), user.zone().getId(), user.isEmailNotify(),
                user.isGoalsShared(), user.getCreatedAt().toString(),
                user.getDeletionScheduledFor() == null ? null : user.getDeletionScheduledFor().toString());

        List<LabelView> labelViews = new ArrayList<>();
        for (Label label : labels.findByUserIdOrderBySortOrderAsc(userId)) {
            labelViews.add(new LabelView(label.getId(), label.getName(), label.getColor(), label.getSortOrder()));
        }
        SettingsView settings = new SettingsView(user.zone().getId(), user.isEmailNotify(), user.getSituation(),
                user.getUseType(), user.isGoalsShared(), labelViews, dayLabels(userId));

        List<ScheduleView> scheduleViews = schedules(userId);
        List<TaskListView> taskListViews = new ArrayList<>();
        for (TaskList list : taskLists.findByUserIdOrderByIdAsc(userId)) {
            taskListViews.add(new TaskListView(list.getClientKey(), list.getTitle(), list.getColor(),
                    list.getCreatedAt().toString(), list.isShared()));
        }
        List<TaskView> taskViews = new ArrayList<>();
        for (Task task : tasks.findByUserIdOrderByIdAsc(userId)) {
            taskViews.add(new TaskView(task.getClientKey(), task.getListKey(), task.getTitle(),
                    task.getNotes(), task.getDueDate() == null ? null : task.getDueDate().toString(),
                    task.getLayer(), task.getSpoons(), task.isCompleted(), task.isStarred(), subtasks(task.getSubtasks()),
                    task.getCreatedAt(), task.getArchivedAt(), task.getArchiveReason(), task.getRevision(), task.getDueTime(), task.getStarredAt()));
        }
        List<GoalView> goalViews = new ArrayList<>();
        for (Goal goal : goals.findByUserIdOrderByIdAsc(userId)) {
            goalViews.add(new GoalView(goal.getId(), goal.getTitle(),
                    goal.getTargetDate() == null ? null : goal.getTargetDate().toString(), goal.isDone(),
                    goal.getDoneAt() == null ? null : goal.getDoneAt().toString(), goal.getCreatedAt().toString()));
        }
        return new AccountExport("2", LocalDateTime.now(clock).toString(), account, settings, scheduleViews,
                taskListViews, taskViews, goalViews);
    }

    @Transactional(readOnly = true)
    public byte[] exportCsvZip(Long userId) {
        AccountExport data = export(userId);
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
                csv(zip, "account.csv", List.of("id", "email", "nickname", "situation", "useType", "timezone",
                                "emailNotify", "goalsShared", "createdAt", "deletionScheduledFor"),
                        List.of(List.of(
                                value(data.account().id()), value(data.account().email()), value(data.account().nickname()),
                                value(data.account().situation()), value(data.account().useType()),
                                value(data.account().timezone()), value(data.account().emailNotify()),
                                value(data.account().goalsShared()), value(data.account().createdAt()),
                                value(data.account().deletionScheduledFor()))));
                csv(zip, "settings.csv", List.of("timezone", "emailNotify", "situation", "useType", "goalsShared"),
                        List.of(List.of(value(data.settings().timezone()), value(data.settings().emailNotify()),
                                value(data.settings().situation()), value(data.settings().useType()),
                                value(data.settings().goalsShared()))));
                List<List<Object>> labelRows = new ArrayList<>();
                for (LabelView label : data.settings().labels()) {
                    labelRows.add(List.of(value(label.id()), value(label.name()), value(label.color()),
                            value(label.sortOrder())));
                }
                csv(zip, "labels.csv", List.of("id", "name", "color", "sortOrder"), labelRows);
                List<List<Object>> dayRows = new ArrayList<>();
                for (DayLabelView day : data.settings().dayLabels()) {
                    dayRows.add(List.of(value(day.date()), value(day.labelId()), value(day.customName()),
                            value(day.customColor())));
                }
                csv(zip, "day-labels.csv", List.of("date", "labelId", "customName", "customColor"), dayRows);
                List<List<Object>> scheduleRows = new ArrayList<>();
                for (ScheduleView s : data.schedules()) {
                    scheduleRows.add(List.of(value(s.id()), value(s.date()), value(s.endDate()), value(s.startTime()),
                            value(s.endTime()), value(s.title()), value(s.remindMinutes()), value(s.privateToMe()),
                            value(s.revision()), value(s.memo()), value(s.memoShared()), value(s.address()),
                            value(s.meetingUrl()), value(s.eventColor()), value(s.deletedAt()), value(s.allDay())));
                }
                csv(zip, "schedules.csv", List.of("id", "date", "endDate", "startTime", "endTime", "title",
                                "remindMinutes", "privateToMe", "revision", "memo", "memoShared", "address",
                                "meetingUrl", "eventColor", "deletedAt", "allDay"),
                        scheduleRows);
                List<List<Object>> listRows = new ArrayList<>();
                for (TaskListView list : data.taskLists()) {
                    listRows.add(List.of(value(list.id()), value(list.title()), value(list.color()),
                            value(list.createdAt()), value(list.shared())));
                }
                csv(zip, "task-lists.csv", List.of("id", "title", "color", "createdAt", "shared"), listRows);
                List<List<Object>> taskRows = new ArrayList<>();
                for (TaskView task : data.tasks()) {
                    taskRows.add(List.of(value(task.id()), value(task.listId()), value(task.title()), value(task.notes()),
                            value(task.dueDate()), value(task.layer()), value(task.spoons()), value(task.completed()),
                            value(task.starred()), jsonText(task.subtasks()), value(task.createdAt()),
                            value(task.archivedAt()), value(task.archiveReason()), value(task.revision()),
                            value(task.dueTime()), value(task.starredAt())));
                }
                csv(zip, "tasks.csv", List.of("id", "listId", "title", "notes", "dueDate", "layer", "spoons",
                                "completed", "starred", "subtasks", "createdAt", "archivedAt", "archiveReason", "revision", "dueTime", "starredAt"),
                        taskRows);
                List<List<Object>> goalRows = new ArrayList<>();
                for (GoalView goal : data.goals()) {
                    goalRows.add(List.of(value(goal.id()), value(goal.title()), value(goal.targetDate()),
                            value(goal.done()), value(goal.doneAt()), value(goal.createdAt())));
                }
                csv(zip, "goals.csv", List.of("id", "title", "targetDate", "done", "doneAt", "createdAt"), goalRows);
            }
            return bytes.toByteArray();
        } catch (java.io.IOException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private List<DayLabelView> dayLabels(Long userId) {
        return db.query("""
                select label_date, label_id, custom_name, custom_color from day_labels
                where user_id = ? order by label_date, id
                """, (r, i) -> new DayLabelView(r.getObject("label_date", LocalDate.class).toString(),
                r.getLong("label_id"), r.getString("custom_name"), r.getString("custom_color")), userId);
    }

    private List<ScheduleView> schedules(Long userId) {
        return db.query("""
                select id, schedule_date, end_date, start_time, end_time, title, remind_minutes, private_to_me,
                       coalesce(revision, 0) as revision, memo, memo_shared, address, meeting_url, event_color, deleted_at, all_day
                from schedules where user_id = ? order by schedule_date, start_time, id
                """, (ResultSet r, int i) -> new ScheduleView(r.getLong("id"),
                r.getObject("schedule_date", LocalDate.class).toString(),
                dateText(r.getObject("end_date", LocalDate.class)),
                timeText(r.getObject("start_time", LocalTime.class)),
                timeText(r.getObject("end_time", LocalTime.class)),
                r.getString("title"), (Integer) r.getObject("remind_minutes", Integer.class),
                r.getBoolean("private_to_me"), r.getLong("revision"), r.getString("memo"),
                r.getBoolean("memo_shared"), r.getString("address"), r.getString("meeting_url"),
                r.getString("event_color"), dateTimeText(r.getObject("deleted_at", LocalDateTime.class)),
                Schedule.resolveAllDay(r.getObject("all_day", Boolean.class),
                        r.getObject("start_time", LocalTime.class), r.getObject("end_time", LocalTime.class))), userId);
    }

    private List<Object> subtasks(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        try {
            return json.readValue(raw, new TypeReference<List<Object>>() {
            });
        } catch (JacksonException invalid) {
            return List.of();
        }
    }

    private String jsonText(Object value) {
        try {
            return json.writeValueAsString(value);
        } catch (JacksonException e) {
            return "[]";
        }
    }

    private static String dateText(LocalDate date) {
        return date == null ? null : date.toString();
    }

    private static String timeText(LocalTime time) {
        return time == null ? null : time.withSecond(0).withNano(0).toString();
    }

    private static String dateTimeText(LocalDateTime value) {
        return value == null ? null : value.toString();
    }

    private static String value(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static void csv(ZipOutputStream zip, String name, List<String> header, List<List<Object>> rows)
            throws java.io.IOException {
        zip.putNextEntry(new ZipEntry(name));
        StringBuilder out = new StringBuilder();
        appendRow(out, header);
        for (List<Object> row : rows) {
            appendRow(out, row);
        }
        zip.write(out.toString().getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static void appendRow(StringBuilder out, List<?> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            String text = cells.get(i) == null ? "" : String.valueOf(cells.get(i));
            if (text.indexOf(',') >= 0 || text.indexOf('"') >= 0 || text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0) {
                out.append('"').append(text.replace("\"", "\"\"")).append('"');
            } else {
                out.append(text);
            }
        }
        out.append('\n');
    }

}
