// 이 파일 한눈에 보기: calendarConfig.ts
// '파란 수업 라벨'을 달력과 선택 창에서 같은 색으로 표시하려면 어디를 봐야 할까요?
// 서버가 알려 주는 색 이름은 blue예요. 아래 LABEL_THEMES의 blue를 보면 화면 색, 분류, 아이콘을 찾을 수 있어요.
// PlannerApp.tsx는 categoryFromLabel로 선택지를 만들고 serverEvents.ts는 각 일정의 표시 값을 구해요.
// 파일 마지막 estimateSpoons는 날짜 라벨의 분류와 시간을 근거로 에너지 소모량을 추정해요.
//
// type은 한 묶음에 어떤 값이 있어야 하는지 정해요. const는 한 번 값을 넣으면 다른 값으로 다시 대입하지 않는 이름이에요.
// class는 여기서는 크기·배경·글자 등을 꾸미는 스타일 이름이에요. dark:가 붙은 꾸밈은 어두운 테마에 적용해요.

import type { CalendarCategoryConfig, ColorLabelConfig, EnergyLayer, MemberConfig } from '../types/calendar';
import { OTHER_ID } from '../../dayLabelChoices';
import { tr, trPreset } from '../../i18n.ts';

// 스마트 플래너의 라벨 색(blue, purple, ...)을 heart-calendar 의 색 이름과 Tailwind class 로 옮긴다.
// 서버 라벨은 이름·색이 자유롭게 바뀌므로, 화면에 보이는 이름은 라벨 이름을 그대로 쓰고
// 색만 아래 표에서 고른다.
// 색 견본(swatch), 선택 표시(check), 작은 일정 상자(chip), 이름표(badge), 점(dot)에 알맞은 꾸밈을 구분해요.
type LabelTheme = {
  colorLabel: string;
  layer: EnergyLayer;
  icon: string;
  swatchClass: string;
  checkClass: string;
  chipClass: string;
  badgeClass: string;
  dotClass: string;
};

// Record<string, LabelTheme>은 색 이름을 열쇠로 LabelTheme 하나를 찾는 표예요.
// 예를 들어 LABEL_THEMES['green'].layer는 'recovery'라서 이 라벨의 일정은 회복으로 계산해요.
const LABEL_THEMES: Record<string, LabelTheme> = {
  blue: {
    colorLabel: 'slate-blue',
    layer: 'focus',
    icon: 'design_services',
    swatchClass: 'bg-light-primary-container dark:bg-dark-primary-container',
    checkClass: 'text-light-primary dark:text-dark-primary',
    chipClass:
      'bg-light-primary-container dark:bg-dark-primary-container text-light-on-primary-container dark:text-dark-on-primary-container',
    badgeClass:
      'bg-light-primary-container dark:bg-dark-primary-container text-light-on-primary-container dark:text-dark-on-primary-container',
    dotClass: 'bg-[#2B5B78]',
  },
  purple: {
    colorLabel: 'lavender-label',
    layer: 'focus',
    icon: 'psychology',
    swatchClass: 'bg-lavender-label',
    checkClass: 'text-lavender-label dark:text-dark-primary',
    chipClass: 'bg-lavender-label text-on-lavender-label',
    badgeClass: 'bg-lavender-label text-on-lavender-label',
    dotClass: 'bg-lavender-label',
  },
  green: {
    colorLabel: 'sage-emerald',
    layer: 'recovery',
    icon: 'spa',
    swatchClass: 'bg-light-tertiary-container dark:bg-dark-tertiary-container',
    checkClass: 'text-light-tertiary dark:text-dark-tertiary',
    chipClass:
      'bg-light-tertiary-container dark:bg-dark-tertiary-container text-light-on-tertiary-container dark:text-dark-on-tertiary-container',
    badgeClass:
      'bg-light-tertiary-container dark:bg-dark-tertiary-container text-light-on-tertiary-container dark:text-dark-on-tertiary-container',
    dotClass: 'bg-[#2A6F58]',
  },
  orange: {
    colorLabel: 'coral-label',
    layer: 'collab',
    icon: 'local_cafe',
    swatchClass: 'bg-coral-label',
    checkClass: 'text-coral-label dark:text-dark-secondary',
    chipClass: 'bg-coral-label text-on-coral-label',
    badgeClass: 'bg-coral-label text-on-coral-label',
    dotClass: 'bg-coral-label',
  },
  teal: {
    colorLabel: 'teal-label',
    layer: 'recovery',
    icon: 'self_improvement',
    swatchClass: 'bg-teal-label',
    checkClass: 'text-teal-label dark:text-dark-tertiary',
    chipClass: 'bg-teal-label text-on-teal-label',
    badgeClass: 'bg-teal-label text-on-teal-label',
    dotClass: 'bg-teal-label',
  },
  yellow: {
    colorLabel: 'amber-label',
    layer: 'collab',
    icon: 'groups',
    swatchClass: 'bg-amber-label',
    checkClass: 'text-amber-label dark:text-dark-secondary',
    chipClass: 'bg-amber-label text-on-amber-label',
    badgeClass: 'bg-amber-label text-on-amber-label',
    dotClass: 'bg-amber-label',
  },
  gray: {
    colorLabel: 'olive-label',
    layer: 'focus',
    icon: 'label',
    swatchClass: 'bg-light-surface-container-highest dark:bg-dark-surface-container-high',
    checkClass: 'text-light-on-surface-variant dark:text-dark-on-surface-variant',
    chipClass: 'bg-olive-label text-on-olive-label',
    badgeClass: 'bg-olive-label text-on-olive-label',
    dotClass: 'bg-olive-label',
  },
};

// 모르는 색을 받았을 때 쓸 회색 설정이에요.
const FALLBACK_THEME = LABEL_THEMES.gray;

// 예를 들어 'sky'를 찾은 값이 undefined라면 ?? 오른쪽의 회색을 돌려줘요.
export function labelTheme(color: string): LabelTheme {
  return LABEL_THEMES[color] ?? FALLBACK_THEME;
}

// 날짜에 라벨을 붙이지 않았을 때 쓰는 "라벨 없음" 칸. 내 캘린더와 팀 달력이 함께 쓴다
// 부를 때마다 만들어서 이름이 지금 고른 언어로 나와요.
export function noLabelCategory(): CalendarCategoryConfig {
  return {
    id: 'none',
    label: tr('라벨 없음'),
    layer: 'focus',
    colorLabel: 'olive-label',
    swatchClass: 'bg-light-surface-container-highest dark:bg-dark-surface-container-high',
    checkClass: 'text-light-on-surface-variant dark:text-dark-on-surface-variant',
    icon: 'label_off',
  };
}

// '라벨 없음'은 필터에서만 써요. 팀원의 같은 이름 라벨도 번호를 합치지 않고 맨 뒤에 둬요.
export function calendarFilters(categories: CalendarCategoryConfig[]) {
  const regular: CalendarCategoryConfig[] = [];
  const other: CalendarCategoryConfig[] = [];
  for (const category of categories) {
    if (category.id === String(OTHER_ID) || category.isOther) other.push(category);
    else regular.push(category);
  }
  return [...regular, noLabelCategory(), ...other];
}

// 필요한 칸만 골라 주는 세 함수예요. blue를 넣으면 첫 함수는 화면용 색 이름 'slate-blue'를 줘요.
export function labelColorKey(color: string): string {
  return labelTheme(color).colorLabel;
}

// 달력에서 부담을 계산하거나 분류별로 숨길 때 사용할 그룹을 줘요.
export function labelLayer(color: string): EnergyLayer {
  return labelTheme(color).layer;
}

// 아이콘 글꼴에 넘길 이름을 줘요. green이면 'spa'예요.
export function labelIcon(color: string): string {
  return labelTheme(color).icon;
}

// 라벨 한 개로 선택지 하나를 만들어요. id가 숫자 7이면 String으로 '7'을 만들어 화면의 선택 값과 맞춰요.
// 기본 라벨의 이름은 고른 언어로 바꾸고, 사용자가 정한 이름은 그대로 둬요. 그래서 두 라벨의 색이 같아도 서로 다른 선택지예요.
export function categoryFromLabel(label: { id: number; name: string; color: string }): CalendarCategoryConfig {
  const theme = labelTheme(label.color);
  return {
    id: String(label.id),
    label: trPreset(label.name),
    ...(label.name === '기타' && { isOther: true }),
    layer: theme.layer,
    colorLabel: theme.colorLabel,
    swatchClass: theme.swatchClass,
    checkClass: theme.checkClass,
    icon: theme.icon,
  };
}

// map은 배열의 각 항목마다 함수를 실행해 결과 배열을 만들어요. 라벨 세 개가 들어오면 표시 정보도 세 개가 나와요.
export function colorLabelConfigs(labels: { id: number; name: string; color: string }[]): ColorLabelConfig[] {
  return labels.map((label) => {
    const theme = labelTheme(label.color);
    return {
      id: theme.colorLabel,
      name: trPreset(label.name),
      category: trPreset(label.name),
      chipClass: theme.chipClass,
      badgeClass: theme.badgeClass,
      dotClass: theme.dotClass,
    };
  });
}

// 화면에 올릴 팀원마다 색을 배정할 때 순서대로 꺼내 쓰는 배열이에요.
const MEMBER_BADGES = [
  'bg-light-secondary-container dark:bg-dark-secondary-container text-light-on-secondary-container dark:text-dark-on-secondary-container',
  'bg-light-primary-container dark:bg-dark-primary-container text-light-on-primary-container dark:text-dark-on-primary-container',
  'bg-amber-label text-on-amber-label',
  'bg-teal-label text-on-teal-label',
  'bg-lavender-label text-on-lavender-label',
  'bg-plum-label text-on-plum-label',
  'bg-olive-label text-on-olive-label',
];

// 기본값 index = 0과 isMe = false는 호출할 때 그 자리를 생략하면 써요.
// 예를 들어 '민수'와 isMe 값 true를 주면 전체 이름에 '(나)'를 붙여요.
export function memberFromUser(
  user: { id: number; nickname: string },
  index = 0,
  isMe = false
): MemberConfig {
  // 내 일정은 '나'로 표시해 팀 달력에서 팀원 일정과 한눈에 구분한다
  // 앞뒤 공백을 지우고 첫 부분을 꺼내요. 결과가 비면 ?로 표시해요.
  const avatarText = isMe ? tr('나') : user.nickname.trim().slice(0, 1) || '?';
  return {
    id: String(user.id),
    name: isMe ? tr('{0} (나)', user.nickname) : user.nickname,
    shortLabel: user.nickname,
    avatarText,
    // %는 나머지를 구해요. 색이 7개면 8번째 사람의 순번 7은 7 % 7 = 0이므로 첫 색을 다시 써요.
    badgeClass: MEMBER_BADGES[index % MEMBER_BADGES.length],
  };
}

// 스푼은 계획의 예상 부담을 비교하기 위한 화면용 숫자예요. 예를 들어 파란 라벨로 09:00~11:00을 잡으면
// 집중 2시간 × 2.5 = 5예요. 회복에 쓰는 시간은 음수예요. 이 계산에 개별 카드 색은 쓰지 않아요.
export function estimateSpoons(
  layer: EnergyLayer,
  start: string,
  end: string,
  isAllDay = false,
  date?: string,
  endDate?: string | null,
): number {
  // 종일 일정은 정확한 활동 시간을 알기 어려워 0을 돌려주고 계산을 끝내요.
  if (isAllDay) return 0;
  // 이 함수 안에서만 쓸 작은 함수예요. '09:30'을 : 기준으로 나눠 두 숫자로 바꾸면 9 × 60 + 30 = 570분이에요.
  const toMinutes = (text: string) => {
    const [h, m] = text.split(':').map(Number);
    return h * 60 + m;
  };
  // 날짜 간격은 같은 기준 시각(UTC 자정)의 차이를 하루의 밀리초 수로 나눠 구해요. 하루는 1,440분이에요.
  // 종료 미정이거나 숫자로 계산할 수 없으면 1시간을 가정해요. 옛 형식의 22:00~07:00은 하루를 더해 9시간이에요.
  const days = date && endDate ? (Date.parse(endDate + 'T00:00:00Z') - Date.parse(date + 'T00:00:00Z')) / 86400000 : 0;
  let minutes = end ? toMinutes(end) - toMinutes(start) + days * 1440 : 60;
  if (!Number.isFinite(minutes)) minutes = 60;
  if (minutes <= 0) minutes += 24 * 60;
  // 최소 0.25시간(15분)으로 잡아요. 조건 ? A : B는 조건이 맞으면 A, 아니면 B를 고르는 표현이에요.
  // 마지막에 2배 한 값을 반올림하고 다시 2로 나눠 0.5 단위로 맞춰요.
  const hours = Math.max(0.25, minutes / 60);
  const rate = layer === 'recovery' ? -1.5 : layer === 'collab' ? 2 : 2.5;
  return Math.round(rate * hours * 2) / 2;
}
