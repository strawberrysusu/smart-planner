// 이 파일 한눈에 보기: seedEvents.ts
// 어디까지가 예시이고 어디부터 실제 화면에 쓰일까요?
// seed는 프로그램이 시작할 때 쓸 값이나 화면을 시험할 예시라는 뜻으로 쓰여요.
// 이 파일의 SEED_EVENTS는 일정 한 건이 어떻게 생겼는지 읽어 볼 수 있는 예시예요.
// 현재 내 달력에 뜨는 일정은 PlannerApp.tsx에서 서버 응답을 받아 serverEvents.ts로 옮겨 와요.
// 여기서 '스프린트 킥오프'를 고쳐도 내 계정의 실제 일정은 바뀌지 않아요.
//
// 반면 TODAY_ISO, 분류 설정, 산책 제안 등은 지금도 화면 코드가 읽어요.
// 아래에서 export는 다른 파일에 공개한다는 뜻이에요. 대괄호 안에는 목록을,
// 중괄호 안에는 한 항목의 이름과 값을 모아요. 예를 들어 목록의 첫 항목은 [0]으로 읽어요.

import type { CalendarCategoryConfig, CalendarEvent, LayerConfig, MemberConfig } from '../types/calendar';

// TaskModal.tsx의 할 일 분류 선택지를 만들어요. 실제 달력 일정의 시간당 부담 계산은
// calendarConfig.ts의 estimateSpoons를 봐요. 여기의 예시 수치와 다를 수 있어요.
export const LAYER_CONFIGS: LayerConfig[] = [
  {
    id: 'focus',
    label: '개인 집중',
    rateLabel: '+3 / 시간',
    defaultRatePerHour: 3,
    icon: 'psychology',
  },
  {
    id: 'collab',
    label: '협업',
    rateLabel: '+2 / 시간',
    defaultRatePerHour: 2,
    icon: 'groups',
  },
  {
    id: 'recovery',
    label: '회복',
    rateLabel: '-2 / 시간',
    defaultRatePerHour: -2,
    icon: 'spa',
  },
];

// 라벨 목록을 따로 받지 못했을 때 쓸 수 있는 기본 분류예요.
// label은 사람이 읽을 이름이고 id는 프로그램이 이 분류를 계속 찾아낼 수 있는 이름이에요.
export const CALENDAR_CATEGORIES: CalendarCategoryConfig[] = [
  {
    id: 'personal',
    label: '내 집중 업무',
    layer: 'focus',
    colorLabel: 'sage-emerald',
    swatchClass: 'bg-light-tertiary-container dark:bg-dark-tertiary-container',
    checkClass: 'text-light-tertiary dark:text-dark-tertiary',
    icon: 'person',
  },
  {
    id: 'family',
    label: '디자인 & UX',
    layer: 'focus',
    colorLabel: 'slate-blue',
    swatchClass: 'bg-light-primary-container dark:bg-dark-primary-container',
    checkClass: 'text-light-primary dark:text-dark-primary',
    icon: 'design_services',
  },
  {
    id: 'team',
    label: '프로덕트 팀',
    layer: 'collab',
    colorLabel: 'amber-label',
    swatchClass: 'bg-amber-label',
    checkClass: 'text-amber-label dark:text-dark-secondary',
    icon: 'groups',
  },
  {
    id: 'fitness',
    label: '리프레시 & 휴식',
    layer: 'recovery',
    colorLabel: 'teal-label',
    swatchClass: 'bg-teal-label',
    checkClass: 'text-teal-label dark:text-dark-tertiary',
    icon: 'coffee',
  },
  {
    id: 'travel',
    label: '출장 & 외근',
    layer: 'recovery',
    colorLabel: 'lavender-label',
    swatchClass: 'bg-lavender-label',
    checkClass: 'text-lavender-label dark:text-dark-primary',
    icon: 'flight_takeoff',
  },
  {
    id: 'social',
    label: '클라이언트 & 미팅',
    layer: 'collab',
    colorLabel: 'plum-label',
    swatchClass: 'bg-plum-label',
    checkClass: 'text-plum-label dark:text-dark-secondary',
    icon: 'handshake',
  },
];

// 첫 예시의 id 'R'과 아래 일정의 members에서 'R'을 찾아 연결해 보세요.
// isVirtual이 true인 항목은 예시 속 회의실이나 기기예요. 실제 팀원은 서버 응답을 사용해요.
export const MEMBER_CONFIGS: MemberConfig[] = [
  {
    id: 'R',
    name: '서연 (나)',
    shortLabel: '서연',
    avatarText: '서',
    isVirtual: false,
    badgeClass: 'bg-light-secondary-container dark:bg-dark-secondary-container text-light-on-secondary-container dark:text-dark-on-secondary-container',
  },
  {
    id: 'M',
    name: '민준',
    shortLabel: '민준',
    avatarText: '민',
    isVirtual: false,
    badgeClass: 'bg-light-primary-container dark:bg-dark-primary-container text-light-on-primary-container dark:text-dark-on-primary-container',
  },
  {
    id: 'K',
    name: '지우',
    shortLabel: '지우',
    avatarText: '지',
    isVirtual: false,
    badgeClass: 'bg-amber-label text-on-amber-label',
  },
  {
    id: 'P',
    name: '회의실 A (대회의실)',
    shortLabel: '회의실 A',
    icon: 'meeting_room',
    isVirtual: true,
    badgeClass: 'bg-teal-label text-on-teal-label',
  },
  {
    id: 'C',
    name: '공용 테스트 기기',
    shortLabel: '테스트 기기',
    icon: 'devices',
    isVirtual: true,
    badgeClass: 'bg-lavender-label text-on-lavender-label',
  },
];

// Omit은 CalendarEvent의 칸 중 id만 빼고 나머지 모양을 쓰도록 해요. 아직 저장하기 전의 제안이에요.
// MobileDayView와 WeekTimeGrid는 아래 고정 날짜와 시각에 제안을 그려요. 실제 추가 요청의 날짜와 제목은
// PlannerApp의 quickAddRecovery가 따로 결정해요.
export const SUGGESTED_WALK_EVENT: Omit<CalendarEvent, 'id'> = {
  title: '오후 20분 리프레시 산책',
  date: '2026-12-09',
  startTime: '15:30',
  endTime: '15:50',
  layer: 'recovery',
  calendarId: 'fitness',
  colorLabel: 'teal-label',
  members: ['R'],
  spoons: -1.5,
  icon: 'spa',
  notes: 'QA 점검과 클라이언트 미팅 전에 잠시 자리에서 일어나 숨을 고르세요.',
};
