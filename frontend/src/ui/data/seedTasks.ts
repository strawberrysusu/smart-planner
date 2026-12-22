import { addDays, todayKey } from '../../dates.ts';
import { trPreset } from '../../i18n.ts';
import type { TaskItem, TaskList } from '../types/calendar.ts';

export function showTask(task: TaskItem): TaskItem {
  return {
    ...task, title: trPreset(task.title), notes: trPreset(task.notes),
    subtasks: task.subtasks.map((st) => ({ ...st, title: trPreset(st.title) })),
  };
}

export function showTaskList(list: TaskList): TaskList {
  return { ...list, title: trPreset(list.title) };
}

export const SEED_TASK_LISTS: TaskList[] = [
  { id: 'list-focus', title: '내 할 일', color: 'primary' },
  { id: 'list-system', title: '함께 하는 일', color: 'secondary' },
  { id: 'list-care', title: '쉬어 가기', color: 'tertiary' },
];

// 새 계정의 예시가 처음부터 기한을 넘기지 않도록 생성일을 기준으로 잡는다.
export function seedTasks(today: string = todayKey()): TaskItem[] {
  return [
    {
      id: 'task-1',
      listId: 'list-focus',
      title: '할 일 화면 둘러보기',
      notes: '왼쪽 동그라미를 누르면 완료로 바뀌어요.',
      dueDate: addDays(today, 0),
      layer: 'focus',
      spoons: 0.5,
      completed: false,
      starred: false,
      subtasks: [],
      createdAt: 1700000001,
    },
    {
      id: 'task-2',
      listId: 'list-focus',
      title: '이번 주 일정 정리하기',
      notes: '근무, 수업, 약속처럼 날짜가 정해진 것부터 적어 보세요.',
      dueDate: addDays(today, 1),
      layer: 'focus',
      spoons: 1.5,
      completed: false,
      starred: true,
      subtasks: [
        { id: 'st-1', title: '정해진 일정 모으기', completed: true },
        { id: 'st-2', title: '캘린더에 옮겨 적기', completed: false },
        { id: 'st-3', title: '쉬는 시간 남겨 두기', completed: false },
      ],
      createdAt: 1700000002,
    },
    {
      id: 'task-3',
      listId: 'list-focus',
      title: '필요한 서류 챙기기',
      notes: '',
      dueDate: addDays(today, 2),
      layer: 'focus',
      spoons: 1,
      completed: false,
      starred: false,
      subtasks: [],
      createdAt: 1700000003,
    },
    {
      id: 'task-4',
      listId: 'list-system',
      title: '함께 만날 시간 정하기',
      notes: '가능한 시간을 두세 개 골라 물어보세요.',
      dueDate: addDays(today, 1),
      layer: 'collab',
      spoons: 1.5,
      completed: false,
      starred: false,
      subtasks: [],
      createdAt: 1700000004,
    },
    {
      id: 'task-5',
      listId: 'list-care',
      title: '동네 한 바퀴 산책',
      notes: '잠깐 걸으면서 쉬어 가세요.',
      dueDate: addDays(today, 0),
      layer: 'recovery',
      spoons: -1.5,
      completed: false,
      starred: false,
      subtasks: [],
      createdAt: 1700000005,
    },
  ];
}
