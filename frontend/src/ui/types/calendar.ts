// 이 파일 한눈에 보기: calendar.ts
// 달력과 할 일 화면에서 주고받는 값의 모양을 적어 둔 곳이에요.
// 예를 들어 '치과 예약' 하나를 눌렀을 때 보이는 제목은 CalendarEvent의 title이에요.
// 서버에서 보낸 일정은 ../../types.ts의 Schedule을 따라와요. ../data/serverEvents.ts의
// makeEvent가 색과 아이콘 등을 붙여 이 파일의 CalendarEvent 모양으로 만들어요.
// 달력에서 고른 한 건이 ../components/EventModal.tsx의 수정 창까지 이어져요.
//
// [기호를 읽어 봐요]
// type은 값의 종류에 이름을 붙여요. | 는 여러 후보 가운데 하나를 고른다는 표시예요.
// interface는 한 덩어리로 묶인 값(객체)에 어떤 이름표와 값이 있어야 하는지 적어요.
// title: string은 제목 칸에 글자가 와야 한다는 뜻이에요. number는 숫자, boolean은 참/거짓이에요.
// ?가 붙은 칸은 생략할 수 있어요. null은 값이 없다고 명시한 경우예요. []는 목록(배열)이에요.
// export로 공개하면 다른 파일에서 import type으로 가져와 코드가 맞는지 검사할 수 있어요.
// 이 선언만으로 데이터가 만들어지거나 서버가 보낸 값이 실행 중에 검증되지는 않아요.

import type { OccurrenceLabel } from '../../types.ts';

// 집중, 협업, 회복 중 하나예요. 이 분류에 따라 예상 에너지 계산법이 달라져요.
export type EnergyLayer = 'focus' | 'collab' | 'recovery';

// 실제 값은 스마트 플래너의 라벨 번호(문자열)와 팀원 번호에서 만든다.
// heart-calendar 의 고정 목록 대신 서버가 준 목록을 그대로 쓸 수 있도록 글자로 넓혀 둔다.
export type CalendarCategory = string;

export type MemberId = string;

// 색 이름을 선택할 때 편집기가 알려 주는 후보예요. 마지막 줄 덕분에 다른 문자열도 허용돼요.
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

// 현재 보기 방식 하나예요. PlannerApp에서 화면을 고를 때 이 값을 확인해요.
export type ViewMode = 'day' | 'week' | 'month' | 'agenda';

// 일정 한 건이에요. 제목이 같은 두 약속도 id로 구별해요. 예를 들어 개인 일정 번호 17은 화면에서 's-17'이에요.
export interface CalendarEvent {
  id: string;
  title: string;
  // '2026-12-09'처럼 연도, 월, 일을 붙인 시작 날짜예요.
  date: string;
  // 끝 날짜가 없는 예전 일정은 ../utils/eventDay.ts가 시각을 보고 밤을 넘기는지 계산해요.
  endDate?: string | null;
  // 서버에 저장된 실제 끝 시각이에요. null이면 종료 미정이므로 화면용 끝 시각과 구별해요.
  sourceEndTime?: string | null;
  // '09:05'처럼 24시간제로 써요. 현재 종일 일정에도 '00:00'이 들어가요.
  startTime: string;
  // 화면에서 쓰는 끝 시각이에요. 종일 일정은 '23:59', 종료 미정이면 표시용 값을 넣어요.
  endTime: string;
  layer: EnergyLayer;
  // 어떤 날짜 라벨로 분류할지 나타내요. 라벨을 달지 않은 경우 'none'도 가능해요.
  calendarId?: CalendarCategory;
  occurrenceLabel?: OccurrenceLabel | null;
  customLabelName?: string;
  customLabelColor?: string;
  // 그림에 칠할 색의 이름이에요. 일정 한 건의 색을 따로 고르면 같은 날짜라도 달라져요.
  colorLabel?: ColorLabelKey;
  // 완료 여부와, 완료하면 받을 보상 스푼이에요. 아래 spoons(예상 부담)와는 달라요.
  completed?: boolean;
  spoonReward?: number;
  // 이 일정을 볼 때 필터에서 확인할 팀원 번호 목록이에요. 'ALL'이면 모든 팀원에 해당해요.
  members?: (MemberId | 'ALL')[];
  // 공휴일 일정 표시용이에요. 날짜 자체의 빨간 글씨는 holidayStore.ts도 살펴보세요.
  isHoliday?: boolean;
  // 예상 부담을 스푼이라는 숫자로 표현해요. 양수는 소모량, 음수는 회복량이에요.
  spoons: number;
  icon: string;
  notes: string; // 계정에 저장된 메모 (공개 시에도 기본은 작성자만)
  legacyLocalNote?: string; // 이 브라우저의 예전 개인 메모. 네트워크에 자동 전송하지 않는다.
  // 일정 자체를 공개할지(privateToMe)와 메모를 함께 보여 줄지(memoShared)는 각각 판단해요.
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

// 입력 창의 분류 이름, 아이콘, 시간당 기본값을 한 묶음으로 써요.
export interface LayerConfig {
  id: EnergyLayer;
  label: string;
  rateLabel: string;
  defaultRatePerHour: number;
  icon: string;
}

// 라벨 이름과 화면 색 정보를 한데 모아요. swatchClass는 색 견본, checkClass는 체크 표시의 꾸밈이에요.
// Exclude는 정해진 후보에서 특정 값을 빼는 도구예요. 여기서는 CalendarCategory가 모든 문자열을
// 허용하므로 'holiday'가 실제로 들어오는 것까지 막지는 못해요.
export interface CalendarCategoryConfig {
  id: Exclude<CalendarCategory, 'holiday'>;
  label: string;
  layer: EnergyLayer;
  colorLabel: ColorLabelKey;
  swatchClass: string;
  checkClass: string;
  icon: string;
  /** 날짜마다 이름을 새로 적는 '기타' 라벨이면 true. label은 고른 언어로 바뀌어서 글자로 구별하지 않아요 */
  isOther?: boolean;
}

// 팀원 목록 한 줄에 쓸 정보예요. 작은 화면에는 줄인 이름을, 원형 그림에는 한 글자 등을 써요.
export interface MemberConfig {
  id: MemberId;
  name: string;
  shortLabel: string;
  avatarText?: string;
  icon?: string;
  isVirtual?: boolean;
  badgeClass: string;
}

// 색 한 가지를 여러 곳에 쓰기 위한 표예요. 작은 일정 상자, 이름표, 점에 맞는 꾸밈을 따로 담아요.
export interface ColorLabelConfig {
  id: ColorLabelKey;
  name: string;
  category: string;
  chipClass: string;
  badgeClass: string;
  dotClass: string;
}

// 하루의 소모(drain)와 회복(recovery), 회복을 빼고 남은 부담(netLoad)이에요.
// 예를 들어 5를 쓰고 2를 회복하면 남은 부담은 3이에요. 계산 순서는 calendarUtils.ts에서 볼 수 있어요.
export interface DaySpoonSummary {
  date: string;
  drain: number;
  recovery: number;
  netLoad: number;
  // 막대 너비의 백분율이에요. calculateDaySpoons에서 최대 100으로 제한해요.
  percent: number;
  isRestOnly: boolean;
}

// 큰 화면 구분이에요. 달력을 선택한 다음에야 일·주·월 중 어떤 ViewMode를 쓸지도 따져요.
export type AppSection = 'calendar' | 'tasks';

// 할 일 안에서 따로 완료를 표시할 수 있는 작은 일 하나예요. 예를 들어 '여행 준비' 중 '짐 싸기'예요.
export interface TaskSubtask {
  id: string;
  title: string;
  completed: boolean;
}

// 할 일 한 건이에요. listId로 아래 목록 하나에 연결하고 dueDate는 마감일이 있을 때만 넣어요.
// 별표(starred)와 완료(completed)는 서로 별개예요. subtasks가 비면 작은 일이 하나도 없는 거예요.
// 실제 저장 장소는 plannerStorage.ts에서 openPlannerStore를 검색해 확인해 보세요.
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
  /** 보관함으로 옮긴 시각(1970년부터 센 밀리초). 없으면 아직 할 일 목록에 있어요 */
  archivedAt?: number;
  /** 보관한 까닭: completed(다 해서), overdue(마감이 지나서) */
  archiveReason?: 'completed' | 'overdue';
}

// 여러 할 일을 묶는 목록이에요. 색은 다음 세 문자열 중에서 고를 수 있어요.
export interface TaskList {
  id: string;
  title: string;
  color: 'primary' | 'secondary' | 'tertiary';
}
