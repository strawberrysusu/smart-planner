import type { CalendarCategoryConfig, ColorLabelConfig, EnergyLayer, MemberConfig } from '../types/calendar';
import { OTHER_ID } from '../../dayLabelChoices';
import { tr, trPreset } from '../../i18n.ts';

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

const FALLBACK_THEME = LABEL_THEMES.gray;

export function labelTheme(color: string): LabelTheme {
  return LABEL_THEMES[color] ?? FALLBACK_THEME;
}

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

export function calendarFilters(categories: CalendarCategoryConfig[]) {
  const regular: CalendarCategoryConfig[] = [];
  const other: CalendarCategoryConfig[] = [];
  for (const category of categories) {
    if (category.id === String(OTHER_ID) || category.isOther) other.push(category);
    else regular.push(category);
  }
  return [...regular, noLabelCategory(), ...other];
}

export function labelColorKey(color: string): string {
  return labelTheme(color).colorLabel;
}

export function labelLayer(color: string): EnergyLayer {
  return labelTheme(color).layer;
}

export function labelIcon(color: string): string {
  return labelTheme(color).icon;
}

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

const MEMBER_BADGES = [
  'bg-light-secondary-container dark:bg-dark-secondary-container text-light-on-secondary-container dark:text-dark-on-secondary-container',
  'bg-light-primary-container dark:bg-dark-primary-container text-light-on-primary-container dark:text-dark-on-primary-container',
  'bg-amber-label text-on-amber-label',
  'bg-teal-label text-on-teal-label',
  'bg-lavender-label text-on-lavender-label',
  'bg-plum-label text-on-plum-label',
  'bg-olive-label text-on-olive-label',
];

export function memberFromUser(
  user: { id: number; nickname: string },
  index = 0,
  isMe = false
): MemberConfig {
  const avatarText = isMe ? tr('나') : user.nickname.trim().slice(0, 1) || '?';
  return {
    id: String(user.id),
    name: isMe ? tr('{0} (나)', user.nickname) : user.nickname,
    shortLabel: user.nickname,
    avatarText,
    badgeClass: MEMBER_BADGES[index % MEMBER_BADGES.length],
  };
}

export function estimateSpoons(
  layer: EnergyLayer,
  start: string,
  end: string,
  isAllDay = false,
  date?: string,
  endDate?: string | null,
): number {
  if (isAllDay) return 0;
  const toMinutes = (text: string) => {
    const [h, m] = text.split(':').map(Number);
    return h * 60 + m;
  };
  const days = date && endDate ? (Date.parse(endDate + 'T00:00:00Z') - Date.parse(date + 'T00:00:00Z')) / 86400000 : 0;
  let minutes = end ? toMinutes(end) - toMinutes(start) + days * 1440 : 60;
  if (!Number.isFinite(minutes)) minutes = 60;
  if (minutes <= 0) minutes += 24 * 60;
  const hours = Math.max(0.25, minutes / 60);
  const rate = layer === 'recovery' ? -1.5 : layer === 'collab' ? 2 : 2.5;
  return Math.round(rate * hours * 2) / 2;
}
