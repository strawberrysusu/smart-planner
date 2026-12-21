// 이 파일 한눈에 보기: seedTasks.ts
// 할 일 탭을 처음 열었는데 이미 할 일이 보일 수 있는 이유가 여기 있어요.
// 서버에 아직 할 일이 없는 계정은 이 예시를 처음 한 번 서버로 올려서 시작해요.
// 저장한 값을 불러오지 못하면 아래 예시를 화면에만 보여 줘요. 저장된 할 일이 빈 배열 []이라면 그 빈 상태는 유지해요.
// 지금 할 일은 달력 일정처럼 서버(/api/tasks)에 저장되고, 이 기기에는 대비본만 남겨요.
//
// TaskList[]는 목록들을, TaskItem[]는 할 일들을 차례대로 담는다는 뜻이에요.
// 한 항목의 중괄호 안을 읽어 보세요. id는 구별할 이름, title은 화면에 보여 줄 제목이에요.
// 형식은 ../types/calendar.ts에, 목록별로 거르는 코드는 ../components/TasksView.tsx에 있어요.

import { addDays, todayKey } from '../../dates.ts';
import { trPreset } from '../../i18n.ts';
import type { TaskItem, TaskList } from '../types/calendar.ts';

// 아래 예시는 한국어로 저장돼 있어서 화면에 보일 때만 고른 언어로 바꿔요. 직접 적은 할 일은 적은 그대로 나와요.
export function showTask(task: TaskItem): TaskItem {
  return {
    ...task, title: trPreset(task.title), notes: trPreset(task.notes),
    subtasks: task.subtasks.map((st) => ({ ...st, title: trPreset(st.title) })),
  };
}

export function showTaskList(list: TaskList): TaskList {
  return { ...list, title: trPreset(list.title) };
}

// 예시 목록 세 개예요. 화면에는 '내 업무'라고 표시하면서 내부에서는 'list-focus'로 찾아요.
export const SEED_TASK_LISTS: TaskList[] = [
  { id: 'list-focus', title: '내 업무', color: 'primary' },
  { id: 'list-system', title: '프로덕트 팀', color: 'secondary' },
  { id: 'list-care', title: '워크스페이스 리프레시', color: 'tertiary' },
];

// 새 계정의 예시가 처음부터 기한을 넘기지 않도록 생성일을 기준으로 잡는다.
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
      // 작은 일 두 개가 모두 끝난 예시예요. 배열이므로 각 항목의 완료 여부를 따로 표시할 수 있어요.
      subtasks: [
        { id: 'st-1', title: '소개 문구 두 줄로 다듬기', completed: true },
        { id: 'st-2', title: '예시 스푼 수치 통일하기', completed: true },
      ],
      // 만든 시점을 비교하는 숫자예요. 예시 값은 작성 순서대로 커져요. 마감일과는 다른 칸이에요.
      createdAt: 1700000001,
    },
    // 두 번째 할 일은 별을 붙여 두었지만 아직 미완료예요. 작은 일 세 개 가운데 첫 번째만 끝났어요.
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
      // 작은 일이 없을 때도 빈 배열을 두면 화면이 같은 방식으로 개수를 셀 수 있어요.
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
    // 회복 활동은 음수로 적어요. 미완료인 이 산책은 해당 마감일에 1.5만큼 회복할 계획으로 계산돼요.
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
