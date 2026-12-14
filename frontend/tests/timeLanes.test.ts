import assert from 'node:assert/strict'
import { test } from 'node:test'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'
import { slicesForDay } from '../src/ui/utils/eventDay.ts'
import { timeLanes } from '../src/ui/utils/timeLanes.ts'

const date = '2026-12-14'
const item = (id: string, startTime: string, endTime: string): CalendarEvent => ({
  id, date, startTime, endTime, title: id, layer: 'focus', spoons: 1, icon: 'work', notes: '',
})

test('동시 3건과 꼬리를 문 교차: 빈 열 재사용, 맞닿는 일정은 별도 그룹, 종일 제외', () => {
  const slices = slicesForDay([
    item('A', '08:00', '09:00'), item('B', '08:00', '10:00'), item('C', '08:30', '09:00'),
    item('D', '09:00', '11:00'), item('E', '11:00', '11:05'), item('F', '11:05', '12:00'),
    { ...item('휴가', '00:00', '00:00'), isAllDay: true },
  ], date)
  const cards = timeLanes(slices)
  assert.deepEqual(cards.map(c => [c.slice.event.id, c.column, c.columns]), [
    ['A', 0, 3], ['B', 1, 3], ['C', 2, 3], ['D', 0, 3], ['E', 0, 1], ['F', 0, 1],
  ])
  assert.equal(cards[4].limit, 11 * 60 + 5)
  assert.equal(slices.length, 7)
})

test('23시 겹침과 새벽 겹침은 각각 분할하고 00시 종료 건은 다음 날에 그리지 않는다', () => {
  const events = [item('야간', '23:00', '01:00'), item('마감', '23:30', '00:00'),
    { ...item('새벽', '00:05', '00:15'), date: '2026-12-15' }]
  const layout = (iso: string) => timeLanes(slicesForDay(events, iso)).map(c =>
    [c.slice.event.id, c.slice.startMinute, c.slice.endMinute, c.column, c.columns])
  assert.deepEqual(layout(date), [['야간', 1380, 1440, 0, 2], ['마감', 1410, 1440, 1, 2]])
  assert.deepEqual(layout('2026-12-15'), [['야간', 0, 60, 0, 2], ['새벽', 5, 15, 1, 2]])
})
