import type { CalendarCategoryConfig, CalendarEvent, LayerConfig, MemberConfig } from '../types/calendar';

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
