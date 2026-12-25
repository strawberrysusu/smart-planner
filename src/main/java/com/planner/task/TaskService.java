package com.planner.task;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.planner.activity.ActivityAction;
import com.planner.activity.ActivityCategory;
import com.planner.activity.ActivityService;
import com.planner.calendar.DateTexts;
import com.planner.common.Letters;
import com.planner.common.RuleException;
import com.planner.notification.NotificationRepository;
import com.planner.team.TeamShares;
import com.planner.user.UserRepository;
import com.planner.task.TaskResponses.Subtask;
import com.planner.task.TaskResponses.TaskBoardResponse;
import com.planner.task.TaskResponses.TaskItemResponse;
import com.planner.task.TaskResponses.TaskListRequest;
import com.planner.task.TaskResponses.TaskListResponse;
import com.planner.task.TaskResponses.TaskRequest;

@Service
public class TaskService {

    private static final Set<String> LAYERS = Set.of("focus", "collab", "recovery");
    private static final Set<String> COLORS = Set.of("primary", "secondary", "tertiary");
    private static final Set<String> ARCHIVE_REASONS = Set.of("completed", "overdue");
    private static final String KEY_PATTERN = "[A-Za-z0-9._:-]+";

    public static final int DEFAULT_PAGE_SIZE = 100;
    public static final int MAX_PAGE_SIZE = 200;

    private final UserRepository users;
    private final TaskRepository taskRepository;
    private final TaskListRepository taskListRepository;
    private final NotificationRepository notificationRepository;
    private final ActivityService activity;
    private final ObjectMapper objectMapper;
    private final TeamShares shares;

    public TaskService(UserRepository users, TaskRepository taskRepository, TaskListRepository taskListRepository,
            NotificationRepository notificationRepository, ActivityService activity, ObjectMapper objectMapper,
            TeamShares shares) {
        this.shares = shares;
        this.users = users;
        this.taskRepository = taskRepository;
        this.taskListRepository = taskListRepository;
        this.notificationRepository = notificationRepository;
        this.activity = activity;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public TaskBoardResponse board(Long userId) {
        return board(userId, null, null);
    }

    // 기존 화면은 page와 size를 모두 생략하고 보드 전체를 받는다.
    @Transactional(readOnly = true)
    public TaskBoardResponse board(Long userId, Integer page, Integer size) {
        boolean paginated = page != null || size != null;
        int pageNumber = page == null ? 0 : page;
        int pageSize = size == null ? DEFAULT_PAGE_SIZE : size;
        if (paginated && (pageNumber < 0 || pageSize < 1 || pageSize > MAX_PAGE_SIZE)) {
            throw new RuleException(HttpStatus.BAD_REQUEST,
                    "페이지는 0 이상, 페이지 크기는 1~" + MAX_PAGE_SIZE + " 사이여야 합니다.");
        }
        List<TaskListResponse> lists = new ArrayList<>();
        for (TaskList list : taskListRepository.findByUserIdOrderByIdAsc(userId)) {
            lists.add(listOf(list));
        }
        List<Task> rows;
        boolean hasMore = false;
        if (!paginated) {
            rows = taskRepository.findByUserIdOrderByIdAsc(userId);
        } else {
            rows = taskRepository.findByUserIdOrderByIdAsc(userId, PageRequest.of(pageNumber, pageSize));
            hasMore = rows.size() == pageSize
                    && taskRepository.countByUserId(userId) > (long) (pageNumber + 1) * pageSize;
        }
        List<TaskItemResponse> tasks = new ArrayList<>();
        for (Task task : rows) {
            tasks.add(itemOf(task));
        }
        return new TaskBoardResponse(lists, tasks, pageNumber, paginated ? pageSize : tasks.size(), hasMore);
    }

    public record CreatedList(TaskListResponse list, boolean created) {
    }

    public record CreatedTask(TaskItemResponse task, boolean created) {
    }

    @Transactional
    public CreatedList createList(Long userId, TaskListRequest request) {
        if (request == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "목록 내용을 다시 보내 주세요.");
        }
        String clientKey = request.id() == null || request.id().isBlank() ? newKey("list") : request.id().strip();
        checkKey(clientKey);
        TaskList earlier = taskListRepository.findByUserIdAndClientKey(userId, clientKey).orElse(null);
        if (earlier != null) {
            return new CreatedList(listOf(earlier), false);
        }
        if (taskListRepository.countByUserId(userId) >= TaskList.MAX_PER_USER) {
            throw new RuleException(HttpStatus.BAD_REQUEST,
                    "할 일 목록은 " + TaskList.MAX_PER_USER + "개까지 만들 수 있어요.");
        }
        String title = cleanTitle(request.title(), TaskList.TITLE_MAX, "목록 이름");
        String color = request.color() == null ? "primary" : request.color().strip();
        if (!COLORS.contains(color)) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "목록 색을 다시 골라 주세요.");
        }
        TaskList saved = taskListRepository.save(new TaskList(userId, clientKey, title, color));
        activity.record(userId, ActivityCategory.TASK, ActivityAction.CREATED, saved.getClientKey(),
                "할 일 목록 '" + saved.getTitle() + "' 추가했어요.");
        return new CreatedList(listOf(saved), true);
    }

    @Transactional
    public TaskListResponse changeListShared(Long userId, String clientKey, boolean shared, List<Long> teamIds) {
        checkKey(clientKey);
        users.findByIdForUpdate(userId).orElseThrow();
        TaskList list = taskListRepository.findByUserIdAndClientKey(userId, clientKey)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "목록을 찾을 수 없습니다."));
        TeamShares.Choice choice = shares.choose(userId, shared, teamIds, list.getTeamIds());
        if (choice == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "공유할 팀을 골라 주세요.");
        }
        list.changeShared(choice.shared(), choice.teamIds());
        activity.record(userId, ActivityCategory.TASK, ActivityAction.UPDATED, clientKey,
                choice.shared() ? "할 일 목록 '" + list.getTitle() + "' 공유 켰어요."
                        : "할 일 목록 '" + list.getTitle() + "' 공유 껐어요.");
        return listOf(list);
    }

    // 할 일에는 휴지통이 없다. 지우는 화면이 보던 개수(shownTasks)와 다르면 다른 기기에서 넣은 할 일이 있을 수 있어 멈춘다.
    @Transactional
    public void deleteList(Long userId, String clientKey, Long shownTasks) {
        checkKey(clientKey);
        // 생성·이동과 같은 회원 잠금을 잡아, 삭제된 목록에 할 일만 남지 않게 한다.
        users.findByIdForUpdate(userId).orElseThrow();
        TaskList list = taskListRepository.findByUserIdAndClientKey(userId, clientKey).orElseThrow(
                () -> new RuleException(HttpStatus.NOT_FOUND, "목록을 찾을 수 없습니다."));
        if (shownTasks == null || taskRepository.countByUserIdAndListKey(userId, clientKey) != shownTasks) {
            throw new RuleException(HttpStatus.CONFLICT,
                    "다른 기기에서 이 목록의 할 일이 바뀌어서 지우지 않았어요. 새로고침해서 확인한 뒤 다시 지워 주세요.");
        }
        // 목록이 하나도 없으면 기기에 저장된 예전 목록을 다시 올린다. 두 기기가 하나씩 지워도 마지막은 남긴다.
        if (taskListRepository.countByUserId(userId) <= 1) {
            throw new RuleException(HttpStatus.CONFLICT, "마지막 할 일 목록은 지울 수 없어요.");
        }
        notificationRepository.deleteByUserAndTaskList(userId, clientKey);
        taskRepository.deleteByUserIdAndListKey(userId, clientKey);
        taskListRepository.deleteByUserIdAndClientKey(userId, clientKey);
        activity.record(userId, ActivityCategory.TASK, ActivityAction.DELETED, clientKey,
                "할 일 목록 '" + list.getTitle() + "' 삭제했어요.");
    }

    @Transactional
    public CreatedTask createTask(Long userId, TaskRequest request) {
        users.findByIdForUpdate(userId).orElseThrow();
        Fields fields = fieldsOf(userId, request, null);
        String clientKey = request.id() == null || request.id().isBlank() ? newKey("task") : request.id().strip();
        checkKey(clientKey);
        Task earlier = taskRepository.findByUserIdAndClientKey(userId, clientKey).orElse(null);
        if (earlier != null) {
            return new CreatedTask(itemOf(earlier), false);
        }
        if (taskRepository.countByUserId(userId) >= Task.MAX_PER_USER) {
            throw new RuleException(HttpStatus.BAD_REQUEST,
                    "할 일은 모두 " + Task.MAX_PER_USER + "개까지 저장할 수 있어요. 지난 할 일을 지운 뒤 넣어 주세요.");
        }
        long createdAt = request.createdAt() == null || request.createdAt() <= 0 ? System.currentTimeMillis()
                : request.createdAt();
        Task task = new Task(userId, clientKey, fields.listKey(), fields.title(),
                fields.notes(), fields.dueDate(), fields.layer(), fields.spoons(), fields.completed(),
                fields.starred(), createdAt, fields.subtasksJson(), fields.archivedAt(), fields.archiveReason());
        task.setDueTime(request.dueTime());
        Task saved = taskRepository.save(task);
        activity.record(userId, ActivityCategory.TASK, ActivityAction.CREATED, saved.getClientKey(),
                "할 일 '" + saved.getTitle() + "' 추가했어요.");
        return new CreatedTask(itemOf(saved), true);
    }

    @Transactional
    public TaskItemResponse updateTask(Long userId, String clientKey, TaskRequest request) {
        Task task = lockTask(userId, clientKey, request == null ? null : request.revision());
        Fields fields = fieldsOf(userId, request, task.getDueDate());
        task.update(fields.listKey(), fields.title(), fields.notes(), fields.dueDate(), fields.layer(),
                fields.spoons(), fields.completed(), fields.starred(), fields.subtasksJson(),
                fields.archivedAt(), fields.archiveReason());
        task.setDueTime(request.dueTime());
        activity.record(userId, ActivityCategory.TASK, ActivityAction.UPDATED, task.getClientKey(),
                "할 일 '" + task.getTitle() + "' 수정했어요.");
        return itemOf(task);
    }

    @Transactional
    public void deleteTask(Long userId, String clientKey, Long revision) {
        Task task = lockTask(userId, clientKey, revision);
        notificationRepository.deleteByTaskId(task.getId());
        taskRepository.delete(task);
        activity.record(userId, ActivityCategory.TASK, ActivityAction.DELETED, clientKey,
                "할 일 '" + task.getTitle() + "' 삭제했어요.");
    }

    private Task lockTask(Long userId, String clientKey, Long revision) {
        checkKey(clientKey);
        users.findByIdForUpdate(userId).orElseThrow();
        Task task = taskRepository.findForUpdate(userId, clientKey)
                .orElseThrow(() -> new RuleException(HttpStatus.NOT_FOUND, "할 일을 찾을 수 없습니다."));
        if (revision == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        if (task.getRevision() != revision) {
            throw new RuleException(HttpStatus.CONFLICT,
                    "다른 곳에서 할 일이 변경되었습니다. 새로고침한 뒤 다시 해 주세요.");
        }
        return task;
    }

    @Transactional(readOnly = true)
    public TaskItemResponse findTask(Long userId, String clientKey) {
        return taskRepository.findByUserIdAndClientKey(userId, clientKey).map(this::itemOf).orElse(null);
    }

    @Transactional(readOnly = true)
    public TaskListResponse findList(Long userId, String clientKey) {
        return taskListRepository.findByUserIdAndClientKey(userId, clientKey).map(this::listOf).orElse(null);
    }

    private Fields fieldsOf(Long userId, TaskRequest request, LocalDate storedDue) {
        if (request == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "할 일 내용을 다시 보내 주세요.");
        }
        String listKey = request.listId() == null ? "" : request.listId().strip();
        checkKey(listKey);
        if (taskListRepository.findByUserIdAndClientKey(userId, listKey).isEmpty()) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "할 일 목록을 다시 골라 주세요.");
        }
        String title = cleanTitle(request.title(), Task.TITLE_MAX, "할 일 제목");
        String notes = request.notes() == null ? "" : Letters.clean(request.notes());
        if (Letters.count(notes) > Task.NOTES_MAX) {
            throw new RuleException(HttpStatus.BAD_REQUEST,
                    "할 일 메모는 " + Task.NOTES_MAX + "자 이하여야 합니다.");
        }
        LocalDate dueDate = dueDateOf(request.dueDate(), storedDue);
        String time = request.dueTime();
        if (time != null && !time.isEmpty() && (dueDate == null || !time.matches("([01][0-9]|2[0-3]):(00|15|30|45)"))) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "마감일과 15분 단위의 마감 시각을 선택해 주세요.");
        }
        String layer = request.layer() == null || request.layer().isBlank() ? "focus" : request.layer().strip();
        if (!LAYERS.contains(layer)) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "할 일 종류를 다시 골라 주세요.");
        }
        double spoons = request.spoons() == null ? 1.0 : request.spoons();
        if (!Double.isFinite(spoons) || spoons < -10 || spoons > 20) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "부하 점수를 다시 적어 주세요.");
        }
        Long archivedAt = request.archivedAt() == null || request.archivedAt() <= 0 ? null : request.archivedAt();
        String archiveReason = request.archiveReason() == null ? null : request.archiveReason().strip();
        if (archivedAt == null) {
            // 마감이 지난 할 일을 복원한 직후 다시 자동 보관되지 않도록 restored를 유지한다.
            archiveReason = "restored".equals(archiveReason) ? archiveReason : null;
        } else if (archiveReason == null || !ARCHIVE_REASONS.contains(archiveReason)) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "보관 까닭을 다시 골라 주세요.");
        }
        return new Fields(listKey, title, notes, dueDate, layer, spoons,
                Boolean.TRUE.equals(request.completed()), Boolean.TRUE.equals(request.starred()),
                subtasksJson(request.subtasks()), archivedAt, archiveReason);
    }

    private LocalDate dueDateOf(String text, LocalDate stored) {
        if (text == null || text.isBlank()) {
            return null;
        }
        // 기존 마감일이 현재 허용 범위를 벗어나도 완료·별표 등 다른 항목은 수정할 수 있어야 한다.
        if (stored != null && stored.toString().equals(text.strip())) {
            return stored;
        }
        LocalDate date = DateTexts.parseDate(text.strip());
        if (date == null) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "마감일이 올바르지 않습니다.");
        }
        return date;
    }

    private String subtasksJson(List<Subtask> subtasks) {
        List<Subtask> clean = new ArrayList<>();
        if (subtasks != null) {
            if (subtasks.size() > Task.SUBTASKS_MAX) {
                throw new RuleException(HttpStatus.BAD_REQUEST,
                        "하위 할 일은 " + Task.SUBTASKS_MAX + "개까지 넣을 수 있어요.");
            }
            for (Subtask subtask : subtasks) {
                if (subtask == null || subtask.title() == null || !Letters.hasVisible(Letters.clean(subtask.title()))) {
                    continue;
                }
                String title = Letters.clean(subtask.title());
                if (Letters.count(title) > Task.SUBTASK_TITLE_MAX) {
                    throw new RuleException(HttpStatus.BAD_REQUEST,
                            "하위 할 일은 " + Task.SUBTASK_TITLE_MAX + "자 이하여야 합니다.");
                }
                String id = subtask.id() == null || subtask.id().isBlank() ? newKey("st") : subtask.id().strip();
                checkKey(id);
                clean.add(new Subtask(id, title, subtask.completed()));
            }
        }
        try {
            return objectMapper.writeValueAsString(clean);
        } catch (JacksonException e) {
            throw new IllegalStateException("하위 할 일을 저장할 수 없습니다.", e);
        }
    }

    private List<Subtask> readSubtasks(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Subtask>>() {
            });
        } catch (JacksonException e) {
            return List.of();
        }
    }

    private String cleanTitle(String raw, int max, String label) {
        if (raw == null || !Letters.hasVisible(Letters.clean(raw))) {
            throw new RuleException(HttpStatus.BAD_REQUEST, label + "을 입력해 주세요.");
        }
        String title = Letters.clean(raw);
        if (Letters.count(title) > max) {
            throw new RuleException(HttpStatus.BAD_REQUEST, label + "은 " + max + "자 이하여야 합니다.");
        }
        return title;
    }

    private void checkKey(String key) {
        if (key == null || key.length() > Task.KEY_MAX || !key.matches(KEY_PATTERN)) {
            throw new RuleException(HttpStatus.BAD_REQUEST, "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.");
        }
    }

    private String newKey(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    private TaskListResponse listOf(TaskList list) {
        return new TaskListResponse(list.getClientKey(), list.getTitle(), list.getColor(), list.isShared(),
                list.getTeamIds());
    }

    private TaskItemResponse itemOf(Task task) {
        return new TaskItemResponse(task.getClientKey(), task.getListKey(), task.getTitle(), task.getNotes(),
                task.getDueDate() == null ? null : task.getDueDate().toString(), task.getLayer(), task.getSpoons(),
                task.isCompleted(), task.isStarred(), readSubtasks(task.getSubtasks()), task.getCreatedAt(),
                task.getArchivedAt(), task.getArchiveReason(), task.getRevision(), task.getDueTime(), task.getStarredAt());
    }

    private record Fields(String listKey, String title, String notes, LocalDate dueDate, String layer, double spoons,
            boolean completed, boolean starred, String subtasksJson, Long archivedAt, String archiveReason) {
    }

}
