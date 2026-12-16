export type WeekStartDay = 'sunday' | 'monday' | 'tuesday' | 'wednesday' | 'thursday' | 'friday' | 'saturday'

export const WEEK_START_ORDER: WeekStartDay[] = [
  'sunday',
  'monday',
  'tuesday',
  'wednesday',
  'thursday',
  'friday',
  'saturday',
]

const WEEK_START_OFFSET: Record<WeekStartDay, number> = {
  sunday: 0,
  monday: 1,
  tuesday: 2,
  wednesday: 3,
  thursday: 4,
  friday: 5,
  saturday: 6,
}

export function weekStartOffset(weekStartsOn: WeekStartDay = 'sunday'): number {
  return WEEK_START_OFFSET[weekStartsOn] ?? 0
}

export function weekColumnWeekday(column: number, weekStartsOn: WeekStartDay = 'sunday'): number {
  return (weekStartOffset(weekStartsOn) + column) % 7
}

export function weekdayOrder<T>(labels: readonly T[], weekStartsOn: WeekStartDay = 'sunday'): T[] {
  const start = weekStartOffset(weekStartsOn)
  return [...labels.slice(start), ...labels.slice(0, start)]
}
