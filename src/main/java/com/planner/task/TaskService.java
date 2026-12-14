package com.planner.task;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import com.planner.common.Letters;
import com.planner.task.TaskResponses.Subtask;
import com.planner.task.TaskResponses.TaskBoardResponse;
import com.planner.task.TaskResponses.TaskItemResponse;
import com.planner.task.TaskResponses.TaskListRequest;
import com.planner.task.TaskResponses.TaskListResponse;
import com.planner.task.TaskResponses.TaskRequest;

// 할 일과 할 일 목록을 저장하고 고치는 곳.
// 화면이 예전에 브라우저(localStorage)에만 두던 할 일을 서버로 옮겨서,
// 서버가 마감 임박을 스스로 찾아 화면 안 알림과 메일을 보낼 수 있게 한다.
@Service
public class TaskService {

    // 화면이 보내는 에너지 층
    private static final Set<String> LAYERS = Set.of("focus", "collab", "recovery");
    // 화면이 고를 수 있는 목록 색
    private static final Set<String> COLORS = Set.of("primary", "secondary", "tertiary");
    // 보관함으로 옮긴 까닭
    private static final Set<String> ARCHIVE_REASONS = Set.of("completed", "overdue");
    // 번호에 쓸 수 있는 글자 (화면은 task-1733..., list-focus, crypto.randomUUID() 의 36자를 보낸다)
    private static final String KEY_PATTERN = "[A-Za-z0-9._:-]+";

    private final TaskRepository taskRepository;
    private final TaskListRepository taskListRepository;
    private final ObjectMapper objectMapper;

    public TaskService(TaskRepository taskRepository, TaskListRepository taskListRepository,
            ObjectMapper objectMapper) {
        this.taskRepository = taskRepository;
        this.taskListRepository = taskListRepository;
        this.objectMapper = objectMapper;
    }

    // 할 일 화면에 필요한 목록과 할 일 전부
    @Transactional(readOnly = true)
    public TaskBoardResponse board(Long userId) {
        List<TaskListResponse> lists = new ArrayList<>();
        for (TaskList list : taskListRepository.findByUserIdOrderByIdAsc(userId)) {
            lists.add(listOf(list));
        }
        List<TaskItemResponse> tasks = new ArrayList<>();
        for (Task task : taskRepository.findByUserIdOrderByIdAsc(userId)) {
            tasks.add(itemOf(task));
        }
        return new TaskBoardResponse(lists, tasks);
    }

    // 목록 만들기의 결과. created = 이번에 새로 만들었는지 (false = 같은 번호로 먼저 만든 목록을 돌려줌)
    public record CreatedList(TaskListResponse list, boolean created) {
    }

    // 할 일 만들기의 결과. created = 이번에 새로 만들었는지
    public record CreatedTask(TaskItemResponse task, boolean created) {
    }

    // 내 할 일 목록을 만든다. 같은 번호로 이미 만든 목록이 있으면 그 목록을 돌려준다
    @Transactional
    public CreatedList createList(Long userId, TaskListRequest request) {
        if (request == null) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, "목록 내용을 다시 보내 주세요.");
        }
        String clientKey = request.id() == null || request.id().isBlank() ? newKey("list") : request.id().strip();
        checkKey(clientKey);
        TaskList earlier = taskListRepository.findByUserIdAndClientKey(userId, clientKey).orElse(null);
        if (earlier != null) {
            return new CreatedList(listOf(earlier), false);
        }
        if (taskListRepository.countByUserId(userId) >= TaskList.MAX_PER_USER) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST,
                    "할 일 목록은 " + TaskList.MAX_PER_USER + "개까지 만들 수 있어요.");
        }
        String title = cleanTitle(request.title(), TaskList.TITLE_MAX, "목록 이름");
        String color = request.color() == null ? "primary" : request.color().strip();
        if (!COLORS.contains(color)) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, "목록 색을 다시 골라 주세요.");
        }
        return new CreatedList(listOf(taskListRepository.save(new TaskList(userId, clientKey, title, color))), true);
    }

    // 목록을 지운다. 그 목록에 있던 할 일도 함께 지운다
    @Transactional
    public void deleteList(Long userId, String clientKey) {
        checkKey(clientKey);
        taskListRepository.findByUserIdAndClientKey(userId, clientKey).orElseThrow(
                () -> new TaskRuleException(HttpStatus.NOT_FOUND, "목록을 찾을 수 없습니다."));
        taskRepository.deleteByUserIdAndListKey(userId, clientKey);
        taskListRepository.deleteByUserIdAndClientKey(userId, clientKey);
    }

    // 내 할 일을 만든다. 같은 번호로 이미 만든 할 일이 있으면 그 할 일을 돌려준다
    @Transactional
    public CreatedTask createTask(Long userId, TaskRequest request) {
        Fields fields = fieldsOf(userId, request);
        String clientKey = request.id() == null || request.id().isBlank() ? newKey("task") : request.id().strip();
        checkKey(clientKey);
        Task earlier = taskRepository.findByUserIdAndClientKey(userId, clientKey).orElse(null);
        if (earlier != null) {
            return new CreatedTask(itemOf(earlier), false);
        }
        if (taskRepository.countByUserId(userId) >= Task.MAX_PER_USER) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST,
                    "할 일은 모두 " + Task.MAX_PER_USER + "개까지 저장할 수 있어요. 지난 할 일을 지운 뒤 넣어 주세요.");
        }
        long createdAt = request.createdAt() == null || request.createdAt() <= 0 ? System.currentTimeMillis()
                : request.createdAt();
        Task saved = taskRepository.save(new Task(userId, clientKey, fields.listKey(), fields.title(),
                fields.notes(), fields.dueDate(), fields.layer(), fields.spoons(), fields.completed(),
                fields.starred(), createdAt, fields.subtasksJson(), fields.archivedAt(), fields.archiveReason()));
        return new CreatedTask(itemOf(saved), true);
    }

    // 내 할 일을 고친다. 내 것이 아니면 없는 것처럼 404
    @Transactional
    public TaskItemResponse updateTask(Long userId, String clientKey, TaskRequest request) {
        checkKey(clientKey);
        Task task = taskRepository.findByUserIdAndClientKey(userId, clientKey)
                .orElseThrow(() -> new TaskRuleException(HttpStatus.NOT_FOUND, "할 일을 찾을 수 없습니다."));
        Fields fields = fieldsOf(userId, request);
        task.update(fields.listKey(), fields.title(), fields.notes(), fields.dueDate(), fields.layer(),
                fields.spoons(), fields.completed(), fields.starred(), fields.subtasksJson(),
                fields.archivedAt(), fields.archiveReason());
        return itemOf(task);
    }

    // 내 할 일을 지운다. 내 것이 아니면 없는 것처럼 404
    @Transactional
    public void deleteTask(Long userId, String clientKey) {
        checkKey(clientKey);
        Task task = taskRepository.findByUserIdAndClientKey(userId, clientKey)
                .orElseThrow(() -> new TaskRuleException(HttpStatus.NOT_FOUND, "할 일을 찾을 수 없습니다."));
        taskRepository.delete(task);
    }

    // 같은 번호로 먼저 만든 할 일 (DB 의 "한 번호 한 줄" 약속에 걸린 뒤 다시 찾을 때). 없으면 null
    @Transactional(readOnly = true)
    public TaskItemResponse findTask(Long userId, String clientKey) {
        return taskRepository.findByUserIdAndClientKey(userId, clientKey).map(this::itemOf).orElse(null);
    }

    // 같은 번호로 먼저 만든 목록. 없으면 null
    @Transactional(readOnly = true)
    public TaskListResponse findList(Long userId, String clientKey) {
        return taskListRepository.findByUserIdAndClientKey(userId, clientKey).map(this::listOf).orElse(null);
    }

    // 요청 값을 검사하고 저장할 모양으로 다듬는다
    private Fields fieldsOf(Long userId, TaskRequest request) {
        if (request == null) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, "할 일 내용을 다시 보내 주세요.");
        }
        // 목록 번호는 반드시 내 목록이어야 한다 (남의 목록에 넣을 수 없다)
        String listKey = request.listId() == null ? "" : request.listId().strip();
        checkKey(listKey);
        if (taskListRepository.findByUserIdAndClientKey(userId, listKey).isEmpty()) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, "할 일 목록을 다시 골라 주세요.");
        }
        String title = cleanTitle(request.title(), Task.TITLE_MAX, "할 일 제목");
        String notes = request.notes() == null ? "" : Letters.clean(request.notes());
        if (Letters.count(notes) > Task.NOTES_MAX) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST,
                    "할 일 메모는 " + Task.NOTES_MAX + "자 이하여야 합니다.");
        }
        LocalDate dueDate = dueDateOf(request.dueDate());
        String layer = request.layer() == null || request.layer().isBlank() ? "focus" : request.layer().strip();
        if (!LAYERS.contains(layer)) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, "할 일 종류를 다시 골라 주세요.");
        }
        double spoons = request.spoons() == null ? 1.0 : request.spoons();
        if (!Double.isFinite(spoons) || spoons < -10 || spoons > 20) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, "스푼 수를 다시 적어 주세요.");
        }
        // 보관함 값은 둘을 함께 보낼 때만 받는다. archivedAt 이 없으면 "보관 안 함"이고,
        // 까닭이 completed/overdue 가 아니면 화면이 보낸 값을 그대로 저장하지 않는다
        Long archivedAt = request.archivedAt() == null || request.archivedAt() <= 0 ? null : request.archivedAt();
        String archiveReason = request.archiveReason() == null ? null : request.archiveReason().strip();
        if (archivedAt == null) {
            archiveReason = null;
        } else if (!ARCHIVE_REASONS.contains(archiveReason)) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, "보관 까닭을 다시 골라 주세요.");
        }
        return new Fields(listKey, title, notes, dueDate, layer, spoons,
                Boolean.TRUE.equals(request.completed()), Boolean.TRUE.equals(request.starred()),
                subtasksJson(request.subtasks()), archivedAt, archiveReason);
    }

    private LocalDate dueDateOf(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(text.strip());
        } catch (DateTimeParseException e) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, "마감일이 올바르지 않습니다.");
        }
    }

    // 하위 할 일을 검사하고 JSON 글자로 만든다
    private String subtasksJson(List<Subtask> subtasks) {
        List<Subtask> clean = new ArrayList<>();
        if (subtasks != null) {
            if (subtasks.size() > Task.SUBTASKS_MAX) {
                throw new TaskRuleException(HttpStatus.BAD_REQUEST,
                        "하위 할 일은 " + Task.SUBTASKS_MAX + "개까지 넣을 수 있어요.");
            }
            for (Subtask subtask : subtasks) {
                if (subtask == null || subtask.title() == null || !Letters.hasVisible(Letters.clean(subtask.title()))) {
                    continue;
                }
                String title = Letters.clean(subtask.title());
                if (Letters.count(title) > Task.SUBTASK_TITLE_MAX) {
                    throw new TaskRuleException(HttpStatus.BAD_REQUEST,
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

    // 저장된 JSON 글자를 하위 할 일 목록으로 되돌린다. 깨졌으면 빈 목록으로 본다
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
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, label + "을 입력해 주세요.");
        }
        String title = Letters.clean(raw);
        if (Letters.count(title) > max) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, label + "은 " + max + "자 이하여야 합니다.");
        }
        return title;
    }

    private void checkKey(String key) {
        if (key == null || key.length() > Task.KEY_MAX || !key.matches(KEY_PATTERN)) {
            throw new TaskRuleException(HttpStatus.BAD_REQUEST, "화면이 오래되었습니다. 새로고침한 뒤 다시 해 주세요.");
        }
    }

    private String newKey(String prefix) {
        return prefix + "-" + UUID.randomUUID();
    }

    private TaskListResponse listOf(TaskList list) {
        return new TaskListResponse(list.getClientKey(), list.getTitle(), list.getColor());
    }

    private TaskItemResponse itemOf(Task task) {
        return new TaskItemResponse(task.getClientKey(), task.getListKey(), task.getTitle(), task.getNotes(),
                task.getDueDate() == null ? null : task.getDueDate().toString(), task.getLayer(), task.getSpoons(),
                task.isCompleted(), task.isStarred(), readSubtasks(task.getSubtasks()), task.getCreatedAt(),
                task.getArchivedAt(), task.getArchiveReason());
    }

    // 검사를 통과한 할 일 값
    private record Fields(String listKey, String title, String notes, LocalDate dueDate, String layer, double spoons,
            boolean completed, boolean starred, String subtasksJson, Long archivedAt, String archiveReason) {
    }

}
