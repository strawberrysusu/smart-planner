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
  { id: 'list-focus', title: '내 업무', color: 'primary' },
  { id: 'list-system', title: '프로덕트 팀', color: 'secondary' },
  { id: 'list-care', title: '워크스페이스 리프레시', color: 'tertiary' },
];

// 예시 마감일은 만드는 날을 기준으로 잡는다. 고정 날짜면 새 계정이 지난 할 일로 시작한다.
export function seedTasks(today: string = todayKey()): TaskItem[] {
  return [
    {
      id: 'task-1',
      listId: 'list-focus',
      title: '온보딩 스푼 안내 문구 최종 정리',
      notes: '신규 팀원이 업무 페이스 조절 개념을 바로 이해할 수 있도록 소개 문구를 두 줄로 압축합니다.',
      dueDate: addDays(today, 0),
      layer: 'focus',
      spoons: 2,
      completed: true,
      starred: true,
      subtasks: [
        { id: 'st-1', title: '소개 문구 두 줄로 다듬기', completed: true },
        { id: 'st-2', title: '예시 스푼 수치 통일하기', completed: true },
      ],
      createdAt: 1700000001,
    },
    {
      id: 'task-2',
      listId: 'list-focus',
      title: '4분기 고객사 제안서 & 데모 환경 준비',
      notes: '공유 드라이브에 최신 KPI 슬라이드와 데모 시나리오 스크립트를 업로드하세요.',
      dueDate: addDays(today, 0),
      layer: 'collab',
      spoons: 1.5,
      completed: false,
      starred: true,
      subtasks: [
        { id: 'st-3', title: '핵심 성과 지표 차트 업데이트', completed: true },
        { id: 'st-4', title: '공용 테스트 기기 데모 계정 점검', completed: false },
        { id: 'st-5', title: '프로덕트 팀과 최종 데크 공유하기', completed: false },
      ],
      createdAt: 1700000002,
    },
    {
      id: 'task-3',
      listId: 'list-focus',
      title: '부산 출장 일정 및 미팅 브리프 확인',
      notes: 'KTX 승차권과 파트너사 방문 체크리스트를 일정 메모에 저장해 두기.',
      dueDate: addDays(today, 1),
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
      title: '컬러 라벨 명도 대비 토큰 검수',
      notes: '홀리데이 와인, 웜 브론즈, 딥 틸, 더스티 플럼의 AA 명도 대비(4.5:1)를 확인합니다.',
      dueDate: addDays(today, 1),
      layer: 'focus',
      spoons: 2,
      completed: true,
      starred: false,
      subtasks: [
        { id: 'st-6', title: '다크 모드 라벨 텍스트 대비 확인', completed: true },
        { id: 'st-7', title: '호버 상태 포커스 링 점검', completed: true },
      ],
      createdAt: 1700000004,
    },
    {
      id: 'task-5',
      listId: 'list-system',
      title: '4분기 출시 체크리스트 문서화',
      notes: '프로덕트 싱크 회의 안건을 준비하고 업데이트된 릴리즈 노트를 공유합니다.',
      dueDate: addDays(today, 2),
      layer: 'collab',
      spoons: 1.5,
      completed: false,
      starred: true,
      subtasks: [
        { id: 'st-8', title: '모바일 화면 QA 스크린샷 첨부', completed: true },
        { id: 'st-9', title: '접근성 라벨 점검 항목 추가', completed: true },
        { id: 'st-10', title: '팀 캘린더에 릴리즈 링크 게시하기', completed: false },
      ],
      createdAt: 1700000005,
    },
    {
      id: 'task-6',
      listId: 'list-care',
      title: '오피스 앞 공원 오후 20분 산책',
      notes: '업무 집중 블록 사이 화면 피로를 풀어주세요.',
      dueDate: addDays(today, 0),
      layer: 'recovery',
      spoons: -1.5,
      completed: false,
      starred: false,
      subtasks: [],
      createdAt: 1700000006,
    },
    {
      id: 'task-7',
      listId: 'list-care',
      title: '오전 싱크 후 따뜻한 허브티 마시기',
      notes: '회의 사이 수분 보충 챙기기.',
      dueDate: addDays(today, 0),
      layer: 'recovery',
      spoons: -1,
      completed: true,
      starred: false,
      subtasks: [],
      createdAt: 1700000007,
    },
  ];
}
