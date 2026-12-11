import { eventEndDate, eventSliceOnDay, minuteClock, originalEndTime, spoonsForSlice, type EventDaySlice } from './eventDay';
export { eventsForDay, eventSliceOnDay } from './eventDay';
import { CALENDAR_CATEGORIES, MEMBER_CONFIGS } from '../data/seedEvents';
import { type CalendarCategory, type CalendarCategoryConfig, type CalendarEvent, type ColorLabelKey, type DaySpoonSummary, type EnergyLayer, type MemberConfig, type MemberId, type TaskItem } from '../types/calendar';

// 서버에서 받은 라벨·팀원 목록을 화면 전체가 같이 쓴다.
// PlannerApp 이 달력을 그리기 전에 setCalendarConfig 로 바꿔 둔다.
let defaultCategories: CalendarCategoryConfig[] = CALENDAR_CATEGORIES;
let defaultMembers: MemberConfig[] = MEMBER_CONFIGS;

export function setCalendarConfig(categories: CalendarCategoryConfig[], members: MemberConfig[]) {
  defaultCategories = categories.length > 0 ? categories : CALENDAR_CATEGORIES;
  defaultMembers = members.length > 0 ? members : MEMBER_CONFIGS;
}

export const WEEKDAY_LABELS = ['일', '월', '화', '수', '목', '금', '토'] as const;
export const WEEKDAY_SHORT_LABELS = ['일', '월', '화', '수', '목', '금', '토'] as const;
const WEEKDAY_TITLE_LABELS = ['일', '월', '화', '수', '목', '금', '토'] as const;

export function parseIsoDate(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d);
}

export function formatIsoDate(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export function addDays(iso: string, delta: number): string {
  const d = parseIsoDate(iso);
  d.setDate(d.getDate() + delta);
  return formatIsoDate(d);
}

export function addMonths(iso: string, delta: number): string {
  const d = parseIsoDate(iso);
  const day = d.getDate();
  d.setDate(1);
  d.setMonth(d.getMonth() + delta);
  const maxDay = new Date(d.getFullYear(), d.getMonth() + 1, 0).getDate();
  d.setDate(Math.min(day, maxDay));
  return formatIsoDate(d);
}

/** Returns Sunday..Saturday ISO dates for the week containing `anchorIso` */
export function getWeekDates(anchorIso: string): string[] {
  const d = parseIsoDate(anchorIso);
  const dayOfWeek = d.getDay(); // 0 = Sun
  const sunday = new Date(d);
  sunday.setDate(d.getDate() - dayOfWeek);
  return Array.from({ length: 7 }, (_, i) => {
    const cur = new Date(sunday);
    cur.setDate(sunday.getDate() + i);
    return formatIsoDate(cur);
  });
}

/** Returns 35 or 42 calendar cells for a month view / mini-calendar */
export function getMonthGridDates(year: number, monthIndex0: number): { iso: string; inMonth: boolean; dayNum: number }[] {
  const firstDay = new Date(year, monthIndex0, 1);
  const startOffset = firstDay.getDay();
  const lastDay = new Date(year, monthIndex0 + 1, 0).getDate();
  const totalCells = startOffset + lastDay <= 35 ? 35 : 42;

  const gridStart = new Date(year, monthIndex0, 1 - startOffset);
  return Array.from({ length: totalCells }, (_, i) => {
    const cur = new Date(gridStart);
    cur.setDate(gridStart.getDate() + i);
    return {
      iso: formatIsoDate(cur),
      inMonth: cur.getMonth() === monthIndex0,
      dayNum: cur.getDate(),
    };
  });
}

/** e.g. "2026년 12월" */
export function formatYearMonth(iso: string): string {
  const d = parseIsoDate(iso);
  return `${d.getFullYear()}년 ${d.getMonth() + 1}월`;
}

/** e.g. "12월 9일 (수)" */
export function formatMonthDay(iso: string): string {
  const d = parseIsoDate(iso);
  const dow = WEEKDAY_TITLE_LABELS[d.getDay()];
  return `${d.getMonth() + 1}월 ${d.getDate()}일 (${dow})`;
}

/** e.g. "2026년 12월 9일 (수)" */
export function formatFullDate(iso: string): string {
  const d = parseIsoDate(iso);
  return `${d.getFullYear()}년 ${formatMonthDay(iso)}`;
}

/** Formats "17:00" -> "오후 5:00" */
export function formatTime12h(hhmm: string): string {
  const [hStr, mStr] = hhmm.split(':');
  const h = Number(hStr);
  const m = Number(mStr);
  const period = h >= 12 ? '오후' : '오전';
  const hour12 = h % 12 === 0 ? 12 : h % 12;
  return `${period} ${hour12}:${String(m).padStart(2, '0')}`;
}

/** Formats "9:05" or "17:00" -> "09:05", "17:00" (24시 기준) */
export function formatTime24h(hhmm: string): string {
  const [hStr, mStr] = hhmm.split(':');
  return `${String(Number(hStr)).padStart(2, '0')}:${String(Number(mStr)).padStart(2, '0')}`;
}

/** Formats hour integer (0..23) -> "오전 9시" */
export function formatHour12h(hour: number): string {
  const period = hour >= 12 ? '오후' : '오전';
  const hour12 = hour % 12 === 0 ? 12 : hour % 12;
  return `${period} ${hour12}시`;
}

export function timeToMinutes(hhmm: string): number {
  const [h, m] = hhmm.split(':').map(Number);
  return h * 60 + m;
}

export function minutesToTime(totalMinutes: number): string {
  const clamped = Math.max(0, Math.min(23 * 60 + 55, totalMinutes));
  const h = Math.floor(clamped / 60);
  const m = clamped % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

export function formatSpoonCount(val: number): string {
  const rounded = Math.round(val * 10) / 10;
  return Number.isInteger(rounded) ? `${rounded}` : `${rounded.toFixed(1)}`;
}

export function formatSignedSpoons(val: number): string {
  const rounded = Math.round(val * 10) / 10;
  if (rounded > 0) return `+${rounded}`;
  return `${rounded}`;
}

export function resolveEventCalendarId(ev: Pick<CalendarEvent, 'calendarId' | 'colorLabel' | 'layer' | 'isHoliday'>): CalendarCategory {
  if (ev.calendarId) return ev.calendarId;
  if (ev.isHoliday || ev.colorLabel === 'holiday-red') return 'holiday';
  if (ev.colorLabel === 'sage-emerald') return 'personal';
  if (ev.colorLabel === 'slate-blue') return 'family';
  if (ev.colorLabel === 'amber-label') return 'team';
  if (ev.colorLabel === 'teal-label') return 'fitness';
  if (ev.colorLabel === 'lavender-label') return 'travel';
  if (ev.colorLabel === 'plum-label') return 'social';
  if (ev.layer === 'collab') return 'team';
  if (ev.layer === 'recovery') return 'fitness';
  return 'personal';
}

export function getCalendarLabel(
  ev: Pick<CalendarEvent, 'calendarId' | 'colorLabel' | 'layer' | 'isHoliday'>,
  categories: { id: string; label: string }[] = defaultCategories
): string {
  const calId = resolveEventCalendarId(ev);
  if (calId === 'holiday') return '공휴일';
  return categories.find((c) => c.id === calId)?.label ?? '내 캘린더';
}

export function getPrimaryMemberConfig(
  ev: Pick<CalendarEvent, 'members'>,
  members: MemberConfig[] = defaultMembers
): MemberConfig | null {
  if (!ev.members || ev.members.length === 0) return null;
  const firstSpecific = ev.members.find((m) => m !== 'ALL');
  if (!firstSpecific) return null;
  return members.find((m) => m.id === firstSpecific) ?? null;
}

export function filterCalendarEvents(
  events: CalendarEvent[],
  options: {
    visibleLayers: Record<EnergyLayer, boolean>;
    activeCalendars: Record<Exclude<CalendarCategory, 'holiday'>, boolean>;
    activeMembers: Record<MemberId, boolean>;
    showHolidays: boolean;
  }
): CalendarEvent[] {
  return events.filter((ev) => {
    const calId = resolveEventCalendarId(ev);
    if (ev.isHoliday || calId === 'holiday') {
      return options.showHolidays;
    }
    if (!options.visibleLayers[ev.layer]) return false;
    if (!options.activeCalendars[calId]) return false;

    const evMembers: readonly (MemberId | 'ALL')[] =
      ev.members && ev.members.length > 0 ? ev.members : ['R'];
    if (evMembers.includes('ALL')) return true;
    return evMembers.some((m) => m !== 'ALL' && options.activeMembers[m]);
  });
}

/** 브라우저의 느슨한 URL 보정(역슬래시, 공백, 생략된 //)을 허용하지 않는다. */
export function safeMeetingUrl(raw: unknown): string {
  if (typeof raw !== 'string') return '';
  const text = raw.trim();
  if (text.length > 2048 || !/^https:\/\//i.test(text) || /[\s\\\p{Cc}\p{Cf}]/u.test(text)) return '';
  const authority = text.slice(8).split(/[/?#]/, 1)[0];
  if (!authority || authority.includes('@')) return '';
  try {
    const url = new URL(text);
    return url.protocol === 'https:' && url.hostname && !url.username && !url.password ? text : '';
  } catch { return ''; }
}

export function resolveEventColorLabel(ev: Pick<CalendarEvent, 'layer' | 'colorLabel' | 'calendarId' | 'isHoliday'>): ColorLabelKey {
  if (ev.colorLabel) return ev.colorLabel;
  const calId = resolveEventCalendarId(ev);
  if (calId === 'holiday') return 'holiday-red';
  const match = defaultCategories.find((c) => c.id === calId);
  if (match) return match.colorLabel;
  if (ev.layer === 'focus') return 'slate-blue';
  if (ev.layer === 'collab') return 'amber-label';
  return 'teal-label';
}

export function getEventColorClasses(ev: Pick<CalendarEvent, 'layer' | 'colorLabel' | 'calendarId' | 'isHoliday'>): {
  card: string;
  compactCard: string;
  chip: string;
  badge: string;
  accentText: string;
  labelName: string;
} {
  const key = resolveEventColorLabel(ev);
  switch (key) {
    case 'holiday-red':
      return {
        card: 'bg-holiday-red text-on-holiday-red hover:opacity-95',
        compactCard:
          'bg-[#F8E5E6] dark:bg-[#3A191B] text-[#7A2E32] dark:text-[#F4C7C9] border border-[#7A2E32]/20 dark:border-[#D48B88]/25 border-l-[3px] border-l-[#7A2E32] dark:border-l-[#D48B88] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-holiday-red text-on-holiday-red',
        badge: 'bg-holiday-red text-on-holiday-red',
        accentText: 'text-on-holiday-red',
        labelName: '홀리데이 와인',
      };
    case 'amber-label':
      return {
        card: 'bg-amber-label text-on-amber-label hover:opacity-95',
        compactCard:
          'bg-[#F5EAD8] dark:bg-[#2F2312] text-[#59421E] dark:text-[#F0DFC4] border border-[#6E5329]/20 dark:border-[#D9B77E]/25 border-l-[3px] border-l-[#6E5329] dark:border-l-[#D9B77E] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-amber-label text-on-amber-label',
        badge: 'bg-amber-label text-on-amber-label',
        accentText: 'text-on-amber-label',
        labelName: '웜 브론즈',
      };
    case 'lavender-label':
      return {
        card: 'bg-lavender-label text-on-lavender-label hover:opacity-95',
        compactCard:
          'bg-[#EAE6F7] dark:bg-[#242038] text-[#3E375C] dark:text-[#DFD8F5] border border-[#4C446E]/20 dark:border-[#A89ED8]/25 border-l-[3px] border-l-[#4C446E] dark:border-l-[#A89ED8] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-lavender-label text-on-lavender-label',
        badge: 'bg-lavender-label text-on-lavender-label',
        accentText: 'text-on-lavender-label',
        labelName: '소프트 라벤더',
      };
    case 'plum-label':
      return {
        card: 'bg-plum-label text-on-plum-label hover:opacity-95',
        compactCard:
          'bg-[#F5E4EE] dark:bg-[#311D2A] text-[#542F47] dark:text-[#F0D2E4] border border-[#663B57]/20 dark:border-[#C98FB4]/25 border-l-[3px] border-l-[#663B57] dark:border-l-[#C98FB4] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-plum-label text-on-plum-label',
        badge: 'bg-plum-label text-on-plum-label',
        accentText: 'text-on-plum-label',
        labelName: '더스티 플럼',
      };
    case 'teal-label':
      return {
        card: 'bg-teal-label text-on-teal-label hover:opacity-95',
        compactCard:
          'bg-[#E1F2F2] dark:bg-[#143031] text-[#1B494B] dark:text-[#C9EAEA] border border-[#235C5E]/20 dark:border-[#68B7BA]/25 border-l-[3px] border-l-[#235C5E] dark:border-l-[#68B7BA] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-teal-label text-on-teal-label',
        badge: 'bg-teal-label text-on-teal-label',
        accentText: 'text-on-teal-label',
        labelName: '딥 틸',
      };
    case 'olive-label':
      return {
        card: 'bg-olive-label text-on-olive-label hover:opacity-95',
        compactCard:
          'bg-[#ECF2E1] dark:bg-[#232B17] text-[#3B4824] dark:text-[#DCE8C8] border border-[#4A592F]/20 dark:border-[#9DB374]/25 border-l-[3px] border-l-[#4A592F] dark:border-l-[#9DB374] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-olive-label text-on-olive-label',
        badge: 'bg-olive-label text-on-olive-label',
        accentText: 'text-on-olive-label',
        labelName: '모스 올리브',
      };
    case 'coral-label':
      return {
        card: 'bg-coral-label text-on-coral-label hover:opacity-95',
        compactCard:
          'bg-[#F7E7E2] dark:bg-[#341E18] text-[#63362B] dark:text-[#F2D3CA] border border-[#784436]/20 dark:border-[#D49483]/25 border-l-[3px] border-l-[#784436] dark:border-l-[#D49483] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-coral-label text-on-coral-label',
        badge: 'bg-coral-label text-on-coral-label',
        accentText: 'text-on-coral-label',
        labelName: '코랄',
      };
    case 'sage-emerald':
      return {
        card: 'bg-light-tertiary-container dark:bg-dark-tertiary-container text-light-on-tertiary-container dark:text-dark-on-tertiary-container hover:opacity-95',
        compactCard:
          'bg-[#E6F4EE] dark:bg-[#132921] text-[#174A38] dark:text-[#C8EBDC] border border-[#2A6F58]/20 dark:border-[#6DB89C]/25 border-l-[3px] border-l-[#2A6F58] dark:border-l-[#6DB89C] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-light-tertiary-container dark:bg-dark-tertiary-container text-light-on-tertiary-container dark:text-dark-on-tertiary-container',
        badge: 'bg-light-tertiary-container dark:bg-dark-tertiary-container text-light-on-tertiary-container dark:text-dark-on-tertiary-container',
        accentText: 'text-light-on-tertiary-container dark:text-dark-on-tertiary-container',
        labelName: '세이지 에메랄드',
      };
    case 'slate-blue':
    default:
      return {
        card: 'bg-light-primary-container dark:bg-dark-primary-container text-light-on-primary-container dark:text-dark-on-primary-container hover:opacity-95',
        compactCard:
          'bg-[#E2F0F8] dark:bg-[#152834] text-[#1B4259] dark:text-[#CBE4F3] border border-[#2B5B78]/20 dark:border-[#8AB8D4]/25 border-l-[3px] border-l-[#2B5B78] dark:border-l-[#8AB8D4] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-light-primary-container dark:bg-dark-primary-container text-light-on-primary-container dark:text-dark-on-primary-container',
        badge: 'bg-light-primary-container dark:bg-dark-primary-container text-light-on-primary-container dark:text-dark-on-primary-container',
        accentText: 'text-light-on-primary-container dark:text-dark-on-primary-container',
        labelName: '슬레이트 블루',
      };
  }
}

/** Whole original interval for search results, details and tooltips. */
export function formatEventSchedule(event: CalendarEvent): string {
  const last = eventEndDate(event);
  const fmt = last.slice(0, 4) !== event.date.slice(0, 4) ? formatFullDate : formatMonthDay;
  const start = fmt(event.date);
  const endTime = originalEndTime(event);
  if (event.isAllDay) return (last === event.date ? start : start + ' ~ ' + fmt(last)) + ' · 종일';
  if (!endTime) return start + ' · ' + formatTime12h(event.startTime) + ' (종료 미정)';
  return start + ' · ' + formatTime12h(event.startTime) + ' ~ ' + (last === event.date ? '' : fmt(last) + ' · ') + formatTime12h(endTime);
}

export function formatSliceTime(slice: EventDaySlice): string {
  if (slice.event.isAllDay) return '종일';
  const start = minuteClock(slice.startMinute);
  if (!originalEndTime(slice.event)) return start + ' (종료 미정)';
  return start + ' ~ ' + minuteClock(slice.endMinute);
}

export function calculateDaySpoons(
  events: CalendarEvent[],
  dateIso: string,
  dailyCapacity: number,
  tasks: TaskItem[] = []
): DaySpoonSummary {
  // 마감일이 이 날인 할 일도 같은 스푼으로 계산한다.
  // 이미 끝낸 일은 실제로 쓴 에너지가 아니라 "남은 부하"에서 빼 둔다.
  const dayTasks = tasks.filter((task) => task.dueDate === dateIso && !task.completed);
  let drain = 0;
  let recovery = 0;

  for (const ev of events) {
    if (ev.isAllDay) continue;
    const slice = eventSliceOnDay(ev, dateIso);
    if (!slice) continue;
    const amount = spoonsForSlice(slice);
    if (amount > 0) drain += amount;
    else recovery -= amount;
  }

  for (const task of dayTasks) {
    if (task.spoons > 0) {
      drain += task.spoons;
    } else if (task.spoons < 0) {
      recovery += Math.abs(task.spoons);
    }
  }

  const isRestOnly = drain === 0 && recovery > 0;
  const netStress = Math.round((drain - recovery) * 10) / 10;
  const netLoad = Math.max(0, netStress);
  const barMagnitude = netStress < 0 ? Math.abs(netStress) : netLoad;
  const percent = Math.min(100, Math.round((barMagnitude / Math.max(1, dailyCapacity)) * 100));

  return {
    date: dateIso,
    drain: Math.round(drain * 10) / 10,
    recovery: Math.round(recovery * 10) / 10,
    netLoad,
    percent,
    isRestOnly,
  };
}

export function calculateWeekSpoons(
  events: CalendarEvent[],
  weekDates: string[],
  dailyCapacity: number,
  tasks: TaskItem[] = []
): {
  totalLoad: number;
  totalDrain: number;
  totalRecovery: number;
  weeklyCapacity: number;
  percent: number;
  idealMin: number;
  idealMax: number;
  statusText: string;
} {
  let totalLoad = 0;
  let totalDrain = 0;
  let totalRecovery = 0;
  for (const d of weekDates) {
    const summary = calculateDaySpoons(events, d, dailyCapacity, tasks);
    totalLoad += summary.netLoad;
    totalDrain += summary.drain;
    totalRecovery += summary.recovery;
  }
  totalLoad = Math.round(totalLoad * 10) / 10;
  totalDrain = Math.round(totalDrain * 10) / 10;
  totalRecovery = Math.round(totalRecovery * 10) / 10;
  const weeklyCapacity = dailyCapacity * 5;
  const ratio = totalLoad / Math.max(1, weeklyCapacity);
  const percent = Math.min(100, Math.round(ratio * 100));
  const idealMin = Math.round(weeklyCapacity * 0.35 * 10) / 10;
  const idealMax = Math.round(weeklyCapacity * 0.75 * 10) / 10;

  let statusText = '균형 잡힌 한 주';
  if (ratio > 0.9) {
    statusText = '휴식 버퍼 필요';
  } else if (ratio > 0.72) {
    statusText = '집중 부하 높음';
  } else if (ratio < 0.35) {
    statusText = '여유로운 한 주';
  }

  return {
    totalLoad,
    totalDrain,
    totalRecovery,
    weeklyCapacity,
    percent,
    idealMin,
    idealMax,
    statusText,
  };
}

export type SpoonZone = 'encouraging' | 'balanced' | 'caution' | 'overload';

export interface SpoonMeterTone {
  zone: SpoonZone;
  label: string;
  barGradientClass: string;
  textClass: string;
  badgeClass: string;
}

export function getSpoonMeterTone(summary: DaySpoonSummary, dailyCapacity: number): SpoonMeterTone {
  if (summary.isRestOnly || summary.netLoad === 0) {
    return {
      zone: 'encouraging',
      label: summary.recovery > 0 ? '휴식 및 회복' : '여유로운 날',
      barGradientClass: 'bg-gradient-to-r from-[#529E81] to-[#006C47] dark:from-[#6DB89C] dark:to-[#9AD3BD]',
      textClass: 'text-[#006C47] dark:text-[#6DB89C]',
      badgeClass: 'bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft',
    };
  }

  const ratio = summary.netLoad / Math.max(1, dailyCapacity);

  if (ratio < 0.35) {
    return {
      zone: 'encouraging',
      label: '가벼운 페이스',
      barGradientClass: 'bg-gradient-to-r from-[#529E81] to-[#235C5E] dark:from-[#6DB89C] dark:to-[#8AB8D4]',
      textClass: 'text-[#006C47] dark:text-[#6DB89C]',
      badgeClass: 'bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft',
    };
  }

  if (ratio <= 0.75) {
    return {
      zone: 'balanced',
      label: '균형 잡힌 페이스',
      barGradientClass: 'bg-gradient-to-r from-[#3E7696] via-[#2B5B78] to-[#1A1C1C] dark:from-[#6E9EBA] dark:via-[#8AB8D4] dark:to-[#D6E8F3]',
      textClass: 'text-light-primary dark:text-dark-primary',
      badgeClass: 'bg-light-primary-soft dark:bg-dark-primary-soft text-light-on-primary-soft dark:text-dark-on-primary-soft',
    };
  }

  if (ratio < 0.95) {
    return {
      zone: 'caution',
      label: '일정 가득함',
      barGradientClass: 'bg-gradient-to-r from-[#2B5B78] via-[#8F6C35] to-[#6E5329] dark:from-[#8AB8D4] dark:via-[#D9B77E] dark:to-[#E29A70]',
      textClass: 'text-light-secondary dark:text-dark-secondary',
      badgeClass: 'bg-light-secondary-soft dark:bg-dark-secondary-soft text-light-on-secondary-soft dark:text-dark-on-secondary-soft',
    };
  }

  return {
    zone: 'overload',
    label: '휴식 필요',
    barGradientClass: 'bg-gradient-to-r from-[#8F6C35] via-[#A6383B] to-[#7A2E32] dark:from-[#D9B77E] dark:via-[#D48B88] dark:to-[#F09A97]',
    textClass: 'text-light-error dark:text-dark-error',
    badgeClass: 'bg-light-error-container dark:bg-dark-error-container text-light-on-error-container dark:text-dark-on-error-container',
  };
}
