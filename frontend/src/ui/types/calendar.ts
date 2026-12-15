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

export type ViewMode = 'day' | 'week' | 'month' | 'agenda';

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
  // 완료 여부와, 완료하면 받을 보상 스푼이에요. 아래 spoons(예상 부담)와는 달라요.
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
  archivedAt?: number;
  archiveReason?: 'completed' | 'overdue';
}

export interface TaskList {
  id: string;
  title: string;
  color: 'primary' | 'secondary' | 'tertiary';
}
