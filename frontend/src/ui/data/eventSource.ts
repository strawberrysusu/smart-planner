// 일정이 어느 달력에서 왔는지(내 달력 / 팀 달력)를 한 곳에서 정한다.
// 화면마다 색만 다른 것이 아니라 아이콘·점선 테두리·이름표까지 같은 규칙을 쓰도록 모아 둔다.
import type { CalendarEvent } from '../types/calendar.ts'

export type EventSourceKind = 'personal' | 'team'

export interface EventSourceMeta {
  source: EventSourceKind
  /** 화면에 그대로 보여 줄 이름 */
  label: string
  /** Material Symbols 이름 */
  icon: string
  /** 아이콘·이름표 배경 */
  badgeClass: string
  /** 작은 점 */
  dotClass: string
  /** 카드 왼쪽 세로선 */
  accentClass: string
  /** 달력 칸의 작은 일정 칩 테두리 */
  chipBorderClass: string
  /** 켜짐/꺼짐을 알려 주는 스위치 색 */
  switchOnClass: string
  /** 아이콘 동그라미 배경 */
  iconClass: string
}

const PERSONAL: EventSourceMeta = {
  source: 'personal',
  label: '내 달력',
  icon: 'person',
  badgeClass:
    'bg-light-primary-soft dark:bg-dark-primary-soft text-light-primary dark:text-dark-primary',
  dotClass: 'bg-light-primary dark:bg-dark-primary',
  accentClass: 'border-l-light-primary dark:border-l-dark-primary',
  chipBorderClass:
    'border border-solid border-light-on-surface/15 dark:border-dark-on-surface/20',
  switchOnClass: 'bg-light-primary dark:bg-dark-primary',
  iconClass:
    'bg-light-primary-soft dark:bg-dark-primary-soft text-light-primary dark:text-dark-primary',
}

const TEAM: EventSourceMeta = {
  source: 'team',
  label: '팀 달력',
  icon: 'groups',
  badgeClass:
    'bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-tertiary dark:text-dark-tertiary',
  dotClass: 'bg-light-tertiary dark:bg-dark-tertiary',
  accentClass: 'border-l-light-tertiary dark:border-l-dark-tertiary',
  chipBorderClass:
    'border border-dashed border-light-on-surface/35 dark:border-dark-on-surface/40',
  switchOnClass: 'bg-light-tertiary dark:bg-dark-tertiary',
  iconClass:
    'bg-light-tertiary-soft dark:bg-dark-tertiary-soft text-light-tertiary dark:text-dark-tertiary',
}

// 예전에 만들어진 일정에는 source 가 없을 수 있다. id 접두사(t- = 팀 달력)로 알아낸다.
export function eventSourceOf(ev: Pick<CalendarEvent, 'id' | 'source'>): EventSourceKind {
  if (ev.source === 'personal' || ev.source === 'team') return ev.source
  return ev.id.startsWith('t-') ? 'team' : 'personal'
}

export function eventSourceMeta(
  ev: Pick<CalendarEvent, 'id' | 'source'>
): EventSourceMeta {
  return eventSourceOf(ev) === 'team' ? TEAM : PERSONAL
}

export function eventSourceMetaFor(source: EventSourceKind): EventSourceMeta {
  return source === 'team' ? TEAM : PERSONAL
}
