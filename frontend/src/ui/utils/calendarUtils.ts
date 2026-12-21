// 이 파일 한눈에 보기: calendarUtils.ts
// 달력을 그릴 때 되풀이되는 계산을 모았어요. 한 번에 다 읽기보다는 궁금한 화면에서 시작해 보세요.
// • 다음 달 버튼을 눌렀을 때 1월 31일이 며칠로 바뀔까요? addMonths에서 날짜를 맞춰요.
// • 월간 달력 맨 앞에 지난달 숫자가 왜 있을까요? getMonthGridDates가 설정한 시작 요일부터 칸을 채워요.
// • 숨긴 팀원의 일정이 왜 사라질까요? filterCalendarEvents가 표시할 일정만 골라요.
// • 일정 시간과 할 일이 어떻게 막대 길이가 될까요? calculateDaySpoons에서 하루치를 합쳐요.
//
// export로 내보낸 함수를 PlannerApp.tsx와 ../components의 여러 화면에서 이름으로 불러와요.
// 괄호 안은 함수가 받을 값이고, 예를 들어 (iso: string): Date는 글자를 받아 Date 객체를 돌려준다는 뜻이에요.
// 여기서는 날짜를 '2026-12-09'처럼 연도·월·일 순서로 쓰고, 시각은 '09:05'처럼 24시간제로 계산해요.

import { eventEndDate, eventSliceOnDay, minuteClock, originalEndTime, spoonsForSlice, type EventDaySlice } from './eventDay';
export { eventsForDay, eventSliceOnDay } from './eventDay';
import { COLOR_CHOICES } from '../../labelColors';
import { CALENDAR_CATEGORIES, MEMBER_CONFIGS } from '../data/seedEvents';
import { type CalendarCategory, type CalendarCategoryConfig, type CalendarEvent, type ColorLabelKey, type DaySpoonSummary, type EnergyLayer, type MemberConfig, type MemberId, type TaskItem } from '../types/calendar';
import { weekColumnWeekday, weekStartOffset, weekdayOrder, type WeekStartDay } from '../../weekStart';
import { currentLanguage, hourOnClock, tr, weekdayLabel, weekdayLabels } from '../../i18n.ts';

// 서버에서 받은 라벨·팀원 목록을 화면 전체가 같이 쓴다.
// PlannerApp 이 달력을 그리기 전에 setCalendarConfig 로 바꿔 둔다.
let defaultCategories: CalendarCategoryConfig[] = CALENDAR_CATEGORIES;
let defaultMembers: MemberConfig[] = MEMBER_CONFIGS;

// let은 나중에 다른 값으로 바꿀 수 있는 이름이에요. 설정을 넘겨받으면 이전 목록을 바꾸고, 빈 배열이면 예시 목록을 써요.
// 한 번 바뀐 값은 같은 파일의 getCalendarLabel과 getPrimaryMemberConfig에서도 읽을 수 있어요.
export function setCalendarConfig(categories: CalendarCategoryConfig[], members: MemberConfig[]) {
  defaultCategories = categories.length > 0 ? categories : CALENDAR_CATEGORIES;
  defaultMembers = members.length > 0 ? members : MEMBER_CONFIGS;
}

// 배열의 첫 칸은 0번이에요. Date의 getDay()도 일요일을 0으로 돌려줘서 그 숫자로 요일을 바로 찾을 수 있어요.

// 날짜 글자를 - 기준으로 나누고 map(Number)로 숫자 세 개를 만들어요. Date는 1월을 0으로 세므로 월에서 1을 빼요.
export function parseIsoDate(iso: string): Date {
  const [y, m, d] = iso.split('-').map(Number);
  return new Date(y, m - 1, d);
}

// 날짜를 다시 글자로 만들어요. getDate는 일, getDay는 요일이에요. padStart(2, '0')은 '9'를 '09'로 맞춰요.
export function formatIsoDate(date: Date): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

// 며칠 이동할지 delta로 받아요. 예를 들어 12월 31일에 1을 더하면 Date가 다음 해 1월 1일로 넘겨 줘요.
export function addDays(iso: string, delta: number): string {
  const d = parseIsoDate(iso);
  d.setDate(d.getDate() + delta);
  return formatIsoDate(d);
}

// 달을 바꾸기 전에 날짜를 1일로 두어요. 1월 31일에서 월만 2월로 바꾸면 없는 2월 31일을 지나 3월로 밀릴 수 있어요.
export function addMonths(iso: string, delta: number): string {
  const d = parseIsoDate(iso);
  const day = d.getDate();
  d.setDate(1);
  d.setMonth(d.getMonth() + delta);
  // 다음 달의 0일은 이번 달의 마지막 날이에요. Math.min으로 작은 쪽을 골라 2026년 1월 31일의 한 달 뒤는 2월 28일이 돼요.
  const maxDay = new Date(d.getFullYear(), d.getMonth() + 1, 0).getDate();
  d.setDate(Math.min(day, maxDay));
  return formatIsoDate(d);
}

// 선택일에서 (요일 - 한 주 시작 요일)만큼 거슬러 가면 그 주의 첫날이에요.
// 예를 들어 한 주가 월요일부터면 수요일(3)은 2일 전 월요일(1)에서 시작해요.
export function getWeekDates(anchorIso: string, weekStartsOn: WeekStartDay = 'sunday'): string[] {
  const d = parseIsoDate(anchorIso);
  const dayOfWeek = d.getDay();
  const diff = (dayOfWeek - weekStartOffset(weekStartsOn) + 7) % 7;
  const weekStart = new Date(d);
  weekStart.setDate(d.getDate() - diff);
  // Array.from으로 일곱 칸을 만들어요. _는 쓰지 않는 값이고 i는 0부터 6까지예요. 매번 첫날을 복사해 i일을 더해요.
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

  // 1일이 화요일이고 한 주가 일요일부터면 앞의 두 칸에 지난달 일요일과 월요일을 넣어요. inMonth를 보고 이달 밖의 날짜를 흐리게 그릴 수 있어요.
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

// 제목용 '2026년 12월'을 만들어요. 역따옴표 안의 ${...}에는 계산한 값이 들어가요.
export function formatYearMonth(iso: string): string {
  const d = parseIsoDate(iso);
  return tr('{0}년 {1}월', d.getFullYear(), d.getMonth() + 1);
}

export function formatMonthName(iso: string): string {
  const d = parseIsoDate(iso);
  return new Intl.DateTimeFormat(currentLanguage(), { month: 'long', timeZone: 'UTC' })
    .format(new Date(Date.UTC(d.getFullYear(), d.getMonth(), 1)));
}

// '12월 9일 (수)'처럼 월·일과 요일을 합쳐요.
export function formatMonthDay(iso: string): string {
  const d = parseIsoDate(iso);
  const dow = weekdayLabel(d.getDay());
  return tr('{0}월 {1}일 ({2})', d.getMonth() + 1, d.getDate(), dow);
}

// 위에서 만든 값 앞에 연도를 붙여요. 같은 계산을 따로 두 번 쓰지 않아도 돼요.
export function formatFullDate(iso: string): string {
  const d = parseIsoDate(iso);
  return tr('{0}년 {1}', d.getFullYear(), formatMonthDay(iso));
}

// '17:00'을 '오후 5:00'으로 읽게 해요. 12로 나눈 나머지가 0인 자정과 정오에는 12를 써요.
export function formatTime12h(hhmm: string): string {
  const [hStr, mStr] = hhmm.split(':');
  const h = Number(hStr);
  const m = Number(mStr);
  const period = h >= 12 ? tr('오후') : tr('오전');
  const clock = `${hourOnClock(h)}:${String(m).padStart(2, '0')}`;
  // 영어는 3:00 PM처럼 시각을 먼저 적어요.
  return currentLanguage() === 'en' ? `${clock} ${period}` : `${period} ${clock}`;
}

// 시간표 왼쪽 눈금처럼 분이 필요 없을 때 숫자 9를 '오전 9시'로 바꿔요.
export function formatHour12h(hour: number): string {
  const period = hour >= 12 ? tr('오후') : tr('오전');
  return tr('{0} {1}시', period, hourOnClock(hour));
}

// 09:30은 자정부터 570분이에요. 한 단위로 바꾸면 시간이 달라도 뺄셈으로 간격을 구할 수 있어요.
export function timeToMinutes(hhmm: string): number {
  const [h, m] = hhmm.split(':').map(Number);
  return h * 60 + m;
}

// 입력 시각의 범위를 00:00~23:55로 제한한 뒤 60으로 나눈 몫과 나머지를 써요. 1,440을 넣어도 다음 날로 넘어가지는 않아요.
export function minutesToTime(totalMinutes: number): string {
  const clamped = Math.max(0, Math.min(23 * 60 + 55, totalMinutes));
  const h = Math.floor(clamped / 60);
  const m = clamped % 60;
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
}

// 예상 부담을 한 자리까지 반올림하고 정수일 때는 .0을 생략해요.
export function formatSpoonCount(val: number): string {
  const rounded = Math.round(val * 10) / 10;
  return Number.isInteger(rounded) ? `${rounded}` : `${rounded.toFixed(1)}`;
}

// 부호를 보여 줄 때는 양수에만 +를 붙여요. 음수는 원래 글자에 -가 포함돼요.
export function formatSignedSpoons(val: number): string {
  const rounded = Math.round(val * 10) / 10;
  if (rounded > 0) return `+${rounded}`;
  return `${rounded}`;
}

// Pick은 일정 전체에서 이 계산에 필요한 칸만 골라 쓰겠다는 선언이에요.
// 라벨 번호가 있으면 그 번호가 우선이에요. 번호가 없는 예시 일정은 색과 분류에서 소속을 찾아요.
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

// 화면에 표시할 라벨 이름을 찾아요. find로 번호가 같은 항목을 찾지 못해도 ?.와 ??가 기본 이름을 돌려줘요.
export function getCalendarLabel(
  ev: Pick<CalendarEvent, 'calendarId' | 'colorLabel' | 'layer' | 'isHoliday' | 'customLabelName'>,
  categories: { id: string; label: string }[] = defaultCategories
): string {
  const calId = resolveEventCalendarId(ev);
  if (calId === 'holiday') return tr('공휴일');
  if (ev.customLabelName) return ev.customLabelName;
  return categories.find((c) => c.id === calId)?.label ?? tr('내 캘린더');
}

// members에서 'ALL'을 제외한 첫 팀원의 표시 정보를 구해요. 팀원을 특정하지 못하면 null이에요.
export function getPrimaryMemberConfig(
  ev: Pick<CalendarEvent, 'members'>,
  members: MemberConfig[] = defaultMembers
): MemberConfig | null {
  if (!ev.members || ev.members.length === 0) return null;
  const firstSpecific = ev.members.find((m) => m !== 'ALL');
  if (!firstSpecific) return null;
  return members.find((m) => m.id === firstSpecific) ?? null;
}

// 달력에 표시할 일정을 추려요. Record는 항목 이름과 켜짐(true)·꺼짐(false)을 짝지어 놓은 표예요.
// filter는 각 일정에 대해 아래 판단이 true인 것만 새 목록에 남겨요. 원래 일정은 지워지지 않아요.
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
      // 공휴일은 전용 스위치로 먼저 결정해요. 일반 일정은 에너지 분류와 라벨이 모두 켜져 있어야 해요.
      return options.showHolidays;
    }
    if (!options.visibleLayers[ev.layer]) return false;
    if (!options.activeCalendars[calId]) return false;

    // 모두('ALL')에게 해당하면 통과해요. 다른 일정은 some으로 해당 팀원 중 한 명이라도 선택됐는지 봐요.
    const evMembers: readonly (MemberId | 'ALL')[] =
      ev.members && ev.members.length > 0 ? ev.members : ['R'];
    if (evMembers.includes('ALL')) return true;
    return evMembers.some((m) => m !== 'ALL' && options.activeMembers[m]);
  });
}

/** 브라우저의 느슨한 URL 보정(역슬래시, 공백, 생략된 //)을 허용하지 않는다. */
// unknown은 어떤 종류의 값이든 올 수 있다는 표시예요. 앞뒤 공백을 지우기 전에 글자가 맞는지부터 확인해요.
// https로 시작하는 주소만 받으며 중간 공백, 역슬래시, 제어 문자 등을 거절해요. 실패의 결과는 빈 문자열이에요.
export function safeMeetingUrl(raw: unknown): string {
  if (typeof raw !== 'string') return '';
  const text = raw.trim();
  if (text.length > 2048 || !/^https:\/\//i.test(text) || /[\s\\\p{Cc}\p{Cf}]/u.test(text)) return '';
  // 주소 첫 부분에 아이디 등이 섞였는지 보고, URL 객체로 해석할 수 있는지도 다시 확인해요.
  // 생성 중 오류가 나면 catch에서 처리해요. 통과해도 실제 회의가 열렸는지까지 뜻하지는 않아요.
  const authority = text.slice(8).split(/[/?#]/, 1)[0];
  if (!authority || authority.includes('@')) return '';
  try {
    const url = new URL(text);
    return url.protocol === 'https:' && url.hostname && !url.username && !url.password ? text : '';
  } catch { return ''; }
}

// 직접 정한 색이 있으면 우선해요. 없으면 공휴일인지, 라벨에 어떤 색이 있는지, 어떤 분류인지 차례로 확인해요.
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
  // switch는 key와 일치하는 case를 찾아요. return을 만나면 여기서 끝나요.
  // 예를 들어 'amber-label'이면 웜 브론즈 묶음을 골라요. 어느 색과도 일치하지 않으면 default를 써요.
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

// 검색이나 상세에서 원본 기간 전체를 보여 줘요. 연도를 넘기면 양쪽에 연도를 붙이도록 사용할 함수(fmt)를 골라요.
export function formatEventSchedule(event: CalendarEvent): string {
  const last = eventEndDate(event);
  const fmt = last.slice(0, 4) !== event.date.slice(0, 4) ? formatFullDate : formatMonthDay;
  const start = fmt(event.date);
  const endTime = originalEndTime(event);
  if (event.isAllDay) return tr('{0} · 종일', (last === event.date ? start : start + ' ~ ' + fmt(last)));
  if (!endTime) return tr('{0} · {1} (종료 미정)', start, formatTime12h(event.startTime));
  return start + ' · ' + formatTime12h(event.startTime) + ' ~ ' + (last === event.date ? '' : fmt(last) + ' · ') + formatTime12h(endTime);
}

// 날짜 한 칸만 볼 때는 잘라 낸 구간을 표시해요. 종료 미정이면 임의로 계산한 끝 시각을 실제 약속처럼 적지 않아요.
export function formatSliceTime(slice: EventDaySlice): string {
  if (slice.event.isAllDay) return tr('종일');
  const start = minuteClock(slice.startMinute);
  if (!originalEndTime(slice.event)) return tr('{0} (종료 미정)', start);
  return start + ' ~ ' + minuteClock(slice.endMinute);
}

export function recoveryTasksForDay(tasks: TaskItem[], date: string) {
  return tasks.filter(task => task.dueDate === date && !task.completed && task.layer === 'recovery');
}

// 하루에 남은 부담을 계산해요. 예를 들어 일정 소모가 5, 마감할 일이 2, 회복이 3이면 남은 부담은 4예요.
// dailyCapacity가 10이라면 막대가 40% 찹니다. tasks를 생략하면 빈 배열 []로 시작해요.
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

  // for ... of는 일정을 하나씩 꺼내요. continue를 만나면 다음 건으로 넘어가요.
  // 여러 날짜리는 eventDay.ts에서 오늘에 해당하는 분량만 가져와 중복해서 더하지 않아요.
  for (const ev of events) {
    if (ev.isAllDay) continue;
    const slice = eventSliceOnDay(ev, dateIso);
    if (!slice) continue;
    const amount = spoonsForSlice(slice);
    if (amount > 0) drain += amount;
    else recovery -= amount;
  }

  // 회복을 뜻하는 음수는 Math.abs로 크기만 구해 회복 쪽에 더해요. 예를 들어 -2는 회복량 2예요.
  for (const task of dayTasks) {
    if (task.spoons > 0) {
      drain += task.spoons;
    } else if (task.spoons < 0) {
      recovery += Math.abs(task.spoons);
    }
  }

  // 부담은 0 아래로 내려가지 않아요. 회복이 더 많으면 막대는 그 차이의 크기를 써요.
  // 계산할 때 분모가 0이 되지 않게 최소 1을 쓰고, 막대가 칸을 벗어나지 않게 최대 100%로 제한해요.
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

// 한 주의 합을 구해요. 매일의 남은 부담을 각각 더하므로 화요일의 초과 회복이 월요일의 부담을 없애지 않아요.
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
  // 일곱 날을 합쳐도 이 화면에서 비교하는 주간 기준량은 하루치의 다섯 배예요.
  // 예를 들어 하루 10이면 주간 기준은 50, 권장 구간은 그중 35~75%인 17.5~37.5예요.
  const weeklyCapacity = dailyCapacity * 5;
  const ratio = totalLoad / Math.max(1, weeklyCapacity);
  const percent = Math.min(100, Math.round(ratio * 100));
  const idealMin = Math.round(weeklyCapacity * 0.35 * 10) / 10;
  const idealMax = Math.round(weeklyCapacity * 0.75 * 10) / 10;

  // 아래 문구는 권장 구간과 별도로 정해요. 위에서부터 처음 맞는 조건 하나만 적용해요. 정확히 90%는 '집중 부하 높음'이에요.
  let statusText = tr('균형 잡힌 한 주');
  if (ratio > 0.9) {
    statusText = tr('휴식 버퍼 필요');
  } else if (ratio > 0.72) {
    statusText = tr('집중 부하 높음');
  } else if (ratio < 0.35) {
    statusText = tr('여유로운 한 주');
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

// 문구와 꾸밈을 따로 결정하면 서로 어긋날 수 있어요. 그래서 네 구간에 맞는 이름과 색을 묶어 놔요.
export type SpoonZone = 'encouraging' | 'balanced' | 'caution' | 'overload';

export interface SpoonMeterTone {
  zone: SpoonZone;
  label: string;
  barGradientClass: string;
  textClass: string;
  badgeClass: string;
}

// 하루치의 남은 부담을 기준량으로 나눠 안내 문구를 골라요. 회복만 있거나 부담이 0인 날은 먼저 처리해요.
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

  // 비율이 35% 미만이면 가벼움, 35~75%면 균형, 75% 초과 95% 미만이면 가득함, 95% 이상이면 휴식 필요예요.
  // 예를 들어 10 중 8이면 0.8이므로 '일정 가득함'과 그에 맞는 색을 함께 돌려줘요.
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
