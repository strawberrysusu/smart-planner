export type EnergyLayer = 'focus' | 'collab' | 'recovery';

// 실제 값은 스마트 플래너의 라벨 번호(문자열)와 팀원 번호에서 만든다.
// heart-calendar 의 고정 목록 대신 서버가 준 목록을 그대로 쓸 수 있도록 글자로 넓혀 둔다.
export type CalendarCategory = string;

export type MemberId = string;

export type ColorLabelKey =
  | 'sage-emerald'
  | 'slate-blue'
  | 'amber-label'
  | 'teal-label'
  | 'lavender-label'
  | 'plum-label'
  | 'olive-label'
  | 'coral-label'
  | 'holiday-red'
  | (string & {});

export type ViewMode = 'day' | 'week' | 'month';

export interface CalendarEvent {
  id: string;
  title: string;
  /** ISO date string YYYY-MM-DD */
  date: string;
  /** Explicit calendar end; null/absent means a legacy single-day or overnight event. */
  endDate?: string | null;
  /** Preserve an unspecified end when editing instead of saving the display fallback. */
  sourceEndTime?: string | null;
  /** Start time in HH:MM (24h), omitted when isAllDay is true */
  startTime: string;
  /** End time in HH:MM (24h), omitted when isAllDay is true */
  endTime: string;
  layer: EnergyLayer;
  /** Semantic calendar grouping (Personal, Family & Home, Product Team, etc.) */
  calendarId?: CalendarCategory;
  /** Optional TimeTree .md named color label for markup pills & cards */
  colorLabel?: ColorLabelKey;
  /** Assigned shared or virtual members ('ALL' applies to everyone) */
  members?: (MemberId | 'ALL')[];
  /** True for public holiday entries controlled by Public holidays toggle */
  isHoliday?: boolean;
  /** Positive for stress/energy load (e.g. +3), negative for stress relief (e.g. -1.5) */
  spoons: number;
  icon: string;
  notes: string; // 계정에 저장된 메모 (공개 시에도 기본은 작성자만)
  legacyLocalNote?: string; // 이 브라우저의 예전 개인 메모. 네트워크에 자동 전송하지 않는다.
  memoShared?: boolean;
  address?: string;
  meetingUrl?: string;
  eventColor?: string;
  isAllDay?: boolean;
  /** 스마트 플래너 서버에 함께 저장하는 "나만 보기" 여부 */
  privateToMe?: boolean;
  /** 시작 몇 분 전에 알릴지 (null = 알림 없음) */
  remindMinutes?: number | null;
}

export interface LayerConfig {
  id: EnergyLayer;
  label: string;
  rateLabel: string;
  defaultRatePerHour: number;
  icon: string;
}

export interface CalendarCategoryConfig {
  id: Exclude<CalendarCategory, 'holiday'>;
  label: string;
  layer: EnergyLayer;
  colorLabel: ColorLabelKey;
  swatchClass: string;
  checkClass: string;
  icon: string;
}

export interface MemberConfig {
  id: MemberId;
  name: string;
  shortLabel: string;
  avatarText?: string;
  icon?: string;
  isVirtual?: boolean;
  badgeClass: string;
}

export interface ColorLabelConfig {
  id: ColorLabelKey;
  name: string;
  category: string;
  chipClass: string;
  badgeClass: string;
  dotClass: string;
}

export interface DaySpoonSummary {
  date: string;
  drain: number;
  recovery: number;
  netLoad: number;
  /** Percentage of daily budget (0..100+) */
  percent: number;
  isRestOnly: boolean;
}

export type AppSection = 'calendar' | 'tasks';

export interface TaskSubtask {
  id: string;
  title: string;
  completed: boolean;
}

export interface TaskItem {
  id: string;
  listId: string;
  title: string;
  notes: string;
  dueDate?: string;
  layer: EnergyLayer;
  spoons: number;
  completed: boolean;
  starred: boolean;
  subtasks: TaskSubtask[];
  createdAt: number;
}

export interface TaskList {
  id: string;
  title: string;
  color: 'primary' | 'secondary' | 'tertiary';
}
