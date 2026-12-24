import { eventEndDate, eventSliceOnDay, minuteClock, originalEndTime, spoonsForSlice, type EventDaySlice } from './eventDay';
export { eventsForDay, eventSliceOnDay } from './eventDay';
import { COLOR_CHOICES } from '../../labelColors';
import { CALENDAR_CATEGORIES, MEMBER_CONFIGS } from '../data/seedEvents';
import { type CalendarCategory, type CalendarCategoryConfig, type CalendarEvent, type ColorLabelKey, type DaySpoonSummary, type EnergyLayer, type MemberConfig, type MemberId, type TaskItem } from '../types/calendar';
import { weekColumnWeekday, weekStartOffset, weekdayOrder, type WeekStartDay } from '../../weekStart';
import { currentLanguage, hourOnClock, tr, weekdayLabel, weekdayLabels } from '../../i18n.ts';

let defaultCategories: CalendarCategoryConfig[] = CALENDAR_CATEGORIES;
let defaultMembers: MemberConfig[] = MEMBER_CONFIGS;

export function setCalendarConfig(categories: CalendarCategoryConfig[], members: MemberConfig[]) {
  defaultCategories = categories.length > 0 ? categories : CALENDAR_CATEGORIES;
  defaultMembers = members.length > 0 ? members : MEMBER_CONFIGS;
}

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

export function getWeekDates(anchorIso: string, weekStartsOn: WeekStartDay = 'sunday'): string[] {
  const d = parseIsoDate(anchorIso);
  const dayOfWeek = d.getDay();
  const diff = (dayOfWeek - weekStartOffset(weekStartsOn) + 7) % 7;
  const weekStart = new Date(d);
  weekStart.setDate(d.getDate() - diff);
  return Array.from({ length: 7 }, (_, i) => {
    const cur = new Date(weekStart);
    cur.setDate(weekStart.getDate() + i);
    return formatIsoDate(cur);
  });
}

export function getWeekdayLabels(weekStartsOn: WeekStartDay = 'sunday', compact = false): string[] {
  return weekdayOrder(weekdayLabels(compact), weekStartsOn);
}

export function weekdayClass(column: number, start: WeekStartDay, saturdayBlue: boolean) {
  const day = weekColumnWeekday(column, start);
  if (day === 6 && saturdayBlue) return 'kr-blue-date';
  return day === 0 || day === 6 ? 'kr-red-date' : 'text-light-on-surface-variant dark:text-dark-on-surface-variant';
}

export function getMonthGridDates(year: number, monthIndex0: number, weekStartsOn: WeekStartDay = 'sunday', minimumWeeks: 5 | 6 = 5): { iso: string; inMonth: boolean; dayNum: number }[] {
  const firstDay = new Date(year, monthIndex0, 1);
  const startOffset = (firstDay.getDay() - weekStartOffset(weekStartsOn) + 7) % 7;
  const lastDay = new Date(year, monthIndex0 + 1, 0).getDate();
  const totalCells = minimumWeeks === 6 || startOffset + lastDay > 35 ? 42 : 35;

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

// 일요일부터 보는 달력에서도 목요일이 든 주를 기준으로 삼으면 ISO 주차와 같다.
export function isoWeekNumber(week: string[]): number {
  const thursday = Date.parse(week.find(iso => parseIsoDate(iso).getDay() === 4) ?? week[0]);
  const newYear = Date.parse(new Date(thursday).toISOString().slice(0, 4) + '-01-01');
  return Math.floor((thursday - newYear) / (7 * 86_400_000)) + 1;
}

export function formatYearMonth(iso: string): string {
  const d = parseIsoDate(iso);
  return tr('{0}년 {1}월', d.getFullYear(), d.getMonth() + 1);
}

export function formatMonthName(iso: string): string {
  const d = parseIsoDate(iso);
  return new Intl.DateTimeFormat(currentLanguage(), { month: 'long', timeZone: 'UTC' })
    .format(new Date(Date.UTC(d.getFullYear(), d.getMonth(), 1)));
}

export function formatMonthDay(iso: string): string {
  const d = parseIsoDate(iso);
  const dow = weekdayLabel(d.getDay());
  return tr('{0}월 {1}일 ({2})', d.getMonth() + 1, d.getDate(), dow);
}

export function formatFullDate(iso: string): string {
  const d = parseIsoDate(iso);
  return tr('{0}년 {1}', d.getFullYear(), formatMonthDay(iso));
}

export function formatTime12h(hhmm: string): string {
  const [hStr, mStr] = hhmm.split(':');
  const h = Number(hStr);
  const m = Number(mStr);
  const period = h >= 12 ? tr('오후') : tr('오전');
  const clock = `${hourOnClock(h)}:${String(m).padStart(2, '0')}`;
  return currentLanguage() === 'en' ? `${clock} ${period}` : `${period} ${clock}`;
}

export function formatHour12h(hour: number): string {
  const period = hour >= 12 ? tr('오후') : tr('오전');
  return tr('{0} {1}시', period, hourOnClock(hour));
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
  ev: Pick<CalendarEvent, 'calendarId' | 'colorLabel' | 'layer' | 'isHoliday' | 'customLabelName'>,
  categories: { id: string; label: string }[] = defaultCategories
): string {
  const calId = resolveEventCalendarId(ev);
  if (calId === 'holiday') return tr('공휴일');
  if (ev.customLabelName) return ev.customLabelName;
  return categories.find((c) => c.id === calId)?.label ?? tr('내 캘린더');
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

const scheduleBackgrounds: Record<string, string> = {
  blue: 'bg-[#2563eb]',
  purple: 'bg-[#8145cd]',
  green: 'bg-[#16834e]',
  orange: 'bg-[#e96c23]',
  teal: 'bg-[#008184]',
  yellow: 'bg-[#f4c235]',
  gray: 'bg-[#697386]',
};

type ColoredEvent = Pick<CalendarEvent, 'layer' | 'colorLabel' | 'calendarId' | 'isHoliday' | 'eventColor' | 'customLabelColor' | 'completed'>;

export function getEventColorClasses(ev: ColoredEvent) {
  const classes = baseEventColorClasses(ev);
  if (!ev.completed) return classes;
  const done = ' opacity-60 line-through';
  return { ...classes, card: classes.card + done, compactCard: classes.compactCard + done, chip: classes.chip + done };
}

function baseEventColorClasses(ev: ColoredEvent): {
  card: string;
  compactCard: string;
  chip: string;
  badge: string;
  accentText: string;
  labelName: string;
} {
  const key = resolveEventColorLabel(ev);
  const chosen = ev.eventColor || ev.customLabelColor;
  const choice = chosen && COLOR_CHOICES.find(c => c.name === chosen);
  if (choice && !ev.isHoliday && key !== 'holiday-red') {
    const accentText = choice.name === 'yellow' || choice.name === 'orange' ? 'text-[#171717]' : 'text-white';
    const chip = scheduleBackgrounds[choice.name] + ' ' + accentText;
    return {
      card: chip + ' hover:opacity-95',
      compactCard: chip + ' border border-current/20 border-l-[3px] border-l-current/60 hover:brightness-95 dark:hover:brightness-110',
      chip,
      badge: chip,
      accentText,
      labelName: tr(choice.text),
    };
  }
  switch (key) {
    case 'holiday-red':
      return {
        card: 'bg-holiday-red text-on-holiday-red hover:opacity-95',
        compactCard:
          'bg-[#F8E5E6] dark:bg-[#3A191B] text-[#7A2E32] dark:text-[#F4C7C9] border border-[#7A2E32]/20 dark:border-[#D48B88]/25 border-l-[3px] border-l-[#7A2E32] dark:border-l-[#D48B88] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-holiday-red text-on-holiday-red',
        badge: 'bg-holiday-red text-on-holiday-red',
        accentText: 'text-on-holiday-red',
        labelName: tr('홀리데이 와인'),
      };
    case 'amber-label':
      return {
        card: 'bg-amber-label text-on-amber-label hover:opacity-95',
        compactCard:
          'bg-[#F5EAD8] dark:bg-[#2F2312] text-[#59421E] dark:text-[#F0DFC4] border border-[#6E5329]/20 dark:border-[#D9B77E]/25 border-l-[3px] border-l-[#6E5329] dark:border-l-[#D9B77E] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-amber-label text-on-amber-label',
        badge: 'bg-amber-label text-on-amber-label',
        accentText: 'text-on-amber-label',
        labelName: tr('웜 브론즈'),
      };
    case 'lavender-label':
      return {
        card: 'bg-lavender-label text-on-lavender-label hover:opacity-95',
        compactCard:
          'bg-[#EAE6F7] dark:bg-[#242038] text-[#3E375C] dark:text-[#DFD8F5] border border-[#4C446E]/20 dark:border-[#A89ED8]/25 border-l-[3px] border-l-[#4C446E] dark:border-l-[#A89ED8] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-lavender-label text-on-lavender-label',
        badge: 'bg-lavender-label text-on-lavender-label',
        accentText: 'text-on-lavender-label',
        labelName: tr('소프트 라벤더'),
      };
    case 'plum-label':
      return {
        card: 'bg-plum-label text-on-plum-label hover:opacity-95',
        compactCard:
          'bg-[#F5E4EE] dark:bg-[#311D2A] text-[#542F47] dark:text-[#F0D2E4] border border-[#663B57]/20 dark:border-[#C98FB4]/25 border-l-[3px] border-l-[#663B57] dark:border-l-[#C98FB4] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-plum-label text-on-plum-label',
        badge: 'bg-plum-label text-on-plum-label',
        accentText: 'text-on-plum-label',
        labelName: tr('더스티 플럼'),
      };
    case 'teal-label':
      return {
        card: 'bg-teal-label text-on-teal-label hover:opacity-95',
        compactCard:
          'bg-[#E1F2F2] dark:bg-[#143031] text-[#1B494B] dark:text-[#C9EAEA] border border-[#235C5E]/20 dark:border-[#68B7BA]/25 border-l-[3px] border-l-[#235C5E] dark:border-l-[#68B7BA] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-teal-label text-on-teal-label',
        badge: 'bg-teal-label text-on-teal-label',
        accentText: 'text-on-teal-label',
        labelName: tr('딥 틸'),
      };
    case 'olive-label':
      return {
        card: 'bg-olive-label text-on-olive-label hover:opacity-95',
        compactCard:
          'bg-[#ECF2E1] dark:bg-[#232B17] text-[#3B4824] dark:text-[#DCE8C8] border border-[#4A592F]/20 dark:border-[#9DB374]/25 border-l-[3px] border-l-[#4A592F] dark:border-l-[#9DB374] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-olive-label text-on-olive-label',
        badge: 'bg-olive-label text-on-olive-label',
        accentText: 'text-on-olive-label',
        labelName: tr('모스 올리브'),
      };
    case 'coral-label':
      return {
        card: 'bg-coral-label text-on-coral-label hover:opacity-95',
        compactCard:
          'bg-[#F7E7E2] dark:bg-[#341E18] text-[#63362B] dark:text-[#F2D3CA] border border-[#784436]/20 dark:border-[#D49483]/25 border-l-[3px] border-l-[#784436] dark:border-l-[#D49483] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-coral-label text-on-coral-label',
        badge: 'bg-coral-label text-on-coral-label',
        accentText: 'text-on-coral-label',
        labelName: tr('코랄'),
      };
    case 'sage-emerald':
      return {
        card: 'bg-light-tertiary-container dark:bg-dark-tertiary-container text-light-on-tertiary-container dark:text-dark-on-tertiary-container hover:opacity-95',
        compactCard:
          'bg-[#E6F4EE] dark:bg-[#132921] text-[#174A38] dark:text-[#C8EBDC] border border-[#2A6F58]/20 dark:border-[#6DB89C]/25 border-l-[3px] border-l-[#2A6F58] dark:border-l-[#6DB89C] hover:brightness-95 dark:hover:brightness-110',
        chip: 'bg-light-tertiary-container dark:bg-dark-tertiary-container text-light-on-tertiary-container dark:text-dark-on-tertiary-container',
        badge: 'bg-light-tertiary-container dark:bg-dark-tertiary-container text-light-on-tertiary-container dark:text-dark-on-tertiary-container',
        accentText: 'text-light-on-tertiary-container dark:text-dark-on-tertiary-container',
        labelName: tr('세이지 에메랄드'),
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
        labelName: tr('슬레이트 블루'),
      };
  }
}

export function formatEventSchedule(event: CalendarEvent): string {
  const last = eventEndDate(event);
  const fmt = last.slice(0, 4) !== event.date.slice(0, 4) ? formatFullDate : formatMonthDay;
  const start = fmt(event.date);
  const endTime = originalEndTime(event);
  if (event.isAllDay) return tr('{0} · 종일', (last === event.date ? start : start + ' ~ ' + fmt(last)));
  if (!endTime) return tr('{0} · {1} (종료 미정)', start, formatTime12h(event.startTime));
  return start + ' · ' + formatTime12h(event.startTime) + ' ~ ' + (last === event.date ? '' : fmt(last) + ' · ') + formatTime12h(endTime);
}

export function formatSliceTime(slice: EventDaySlice): string {
  if (slice.event.isAllDay) return tr('종일');
  const start = minuteClock(slice.startMinute);
  if (!originalEndTime(slice.event)) return tr('{0} (종료 미정)', start);
  return start + ' ~ ' + minuteClock(slice.endMinute);
}

export function dueTasksForDay<T extends Pick<TaskItem, 'dueDate' | 'completed' | 'archivedAt'>>(tasks: T[], date: string) {
  return tasks.filter(task => task.dueDate === date && !task.completed && !task.archivedAt);
}

// 달력 날짜칸에 체크줄로 보여줄 할 일. 끝낸 할 일은 줄을 긋고 아래로 보낸다.
export function monthTasksForDay(tasks: TaskItem[], date: string) {
  return tasks
    .filter(task => task.dueDate === date && (task.completed || !task.archivedAt))
    .sort((a, b) => Number(a.completed) - Number(b.completed));
}

export function recoveryTasksForDay(tasks: TaskItem[], date: string) {
  return dueTasksForDay(tasks, date).filter(task => task.layer === 'recovery');
}

export function calculateDaySpoons(
  events: CalendarEvent[],
  dateIso: string,
  dailyCapacity: number,
  tasks: Pick<TaskItem, 'dueDate' | 'completed' | 'spoons' | 'archivedAt'>[] = []
): DaySpoonSummary {
  const dayTasks = dueTasksForDay(tasks, dateIso);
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
  zone: 'light' | 'balanced' | 'excess';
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
  const percent = Math.round(ratio * 100);
  const idealMin = Math.round(weeklyCapacity * 0.35 * 10) / 10;
  const idealMax = Math.round(weeklyCapacity * 0.75 * 10) / 10;
  const zone = totalLoad < idealMin ? 'light' : totalLoad > idealMax ? 'excess' : 'balanced';
  const statusText = zone === 'light' ? tr('여유로운 한 주')
    : zone === 'balanced' ? tr('균형 잡힌 한 주')
    : ratio > 0.9 ? tr('휴식 버퍼 필요') : tr('집중 부하 높음');

  return {
    totalLoad,
    totalDrain,
    totalRecovery,
    weeklyCapacity,
    percent,
    idealMin,
    idealMax,
    zone,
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
      label: summary.recovery > 0 ? tr('휴식 및 회복') : tr('여유로운 날'),
      barGradientClass: 'bg-gradient-to-r from-[#529E81] to-[#006C47] dark:from-[#6DB89C] dark:to-[#9AD3BD]',
      textClass: 'text-[#006C47] dark:text-[#6DB89C]',
      badgeClass: 'bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft',
    };
  }

  const ratio = summary.netLoad / Math.max(1, dailyCapacity);

  if (ratio < 0.35) {
    return {
      zone: 'encouraging',
      label: tr('가벼운 페이스'),
      barGradientClass: 'bg-gradient-to-r from-[#529E81] to-[#235C5E] dark:from-[#6DB89C] dark:to-[#8AB8D4]',
      textClass: 'text-[#006C47] dark:text-[#6DB89C]',
      badgeClass: 'bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-on-tertiary-soft dark:text-dark-on-tertiary-soft',
    };
  }

  if (ratio <= 0.75) {
    return {
      zone: 'balanced',
      label: tr('균형 잡힌 페이스'),
      barGradientClass: 'bg-gradient-to-r from-[#3E7696] via-[#2B5B78] to-[#1A1C1C] dark:from-[#6E9EBA] dark:via-[#8AB8D4] dark:to-[#D6E8F3]',
      textClass: 'text-light-primary dark:text-dark-primary',
      badgeClass: 'bg-light-primary-soft dark:bg-dark-primary-soft text-light-on-primary-soft dark:text-dark-on-primary-soft',
    };
  }

  if (ratio < 0.95) {
    return {
      zone: 'caution',
      label: tr('일정 가득함'),
      barGradientClass: 'bg-gradient-to-r from-[#2B5B78] via-[#8F6C35] to-[#6E5329] dark:from-[#8AB8D4] dark:via-[#D9B77E] dark:to-[#E29A70]',
      textClass: 'text-light-secondary dark:text-dark-secondary',
      badgeClass: 'bg-light-secondary-soft dark:bg-dark-secondary-soft text-light-on-secondary-soft dark:text-dark-on-secondary-soft',
    };
  }

  return {
    zone: 'overload',
    label: tr('휴식 필요'),
    barGradientClass: 'bg-gradient-to-r from-[#8F6C35] via-[#A6383B] to-[#7A2E32] dark:from-[#D9B77E] dark:via-[#D48B88] dark:to-[#F09A97]',
    textClass: 'text-light-error dark:text-dark-error',
    badgeClass: 'bg-light-error-container dark:bg-dark-error-container text-light-on-error-container dark:text-dark-on-error-container',
  };
}
