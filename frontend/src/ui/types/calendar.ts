import type { OccurrenceLabel } from '../../types.ts';

export type EnergyLayer = 'focus' | 'collab' | 'recovery';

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

export type ViewMode = 'schedule' | 'day' | '2day' | '3day' | 'days' | 'week' | 'month';

export interface CalendarEvent {
  id: string;
  title: string;
  date: string;
  endDate?: string | null;
  sourceEndTime?: string | null;
  startTime: string;
  endTime: string;
  layer: EnergyLayer;
  calendarId?: CalendarCategory;
  occurrenceLabel?: OccurrenceLabel | null;
  customLabelName?: string;
  customLabelColor?: string;
  colorLabel?: ColorLabelKey;
  // 완료 보상은 예상 부담(spoons)과 별개다.
  completed?: boolean;
  spoonReward?: number;
  members?: (MemberId | 'ALL')[];
  isHoliday?: boolean;
  spoons: number;
  icon: string;
  notes: string;
  legacyLocalNote?: string;
  memoShared?: boolean;
  address?: string;
  meetingUrl?: string;
  eventColor?: string;
  isAllDay?: boolean;
  privateToMe?: boolean;
  teamIds?: number[];
  important?: boolean;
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
  isOther?: boolean;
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

export interface DaySpoonSummary {
  date: string;
  drain: number;
  recovery: number;
  netLoad: number;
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
  revision?: number;
  id: string;
  listId: string;
  title: string;
  notes: string;
  dueDate?: string;
  dueTime?: string;
  starredAt?: number;
  layer: EnergyLayer;
  spoons: number;
  completed: boolean;
  starred: boolean;
  subtasks: TaskSubtask[];
  createdAt: number;
  archivedAt?: number;
  // 'restored'는 archivedAt 없이 남는 표시: 지난 마감이어도 다시 자동 보관하지 않는다.
  archiveReason?: 'completed' | 'overdue' | 'restored';
}

export interface TaskList {
  id: string;
  title: string;
  color: 'primary' | 'secondary' | 'tertiary';
  shared?: boolean;
  teamIds?: number[];
}
