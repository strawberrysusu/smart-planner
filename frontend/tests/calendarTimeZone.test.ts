import assert from 'node:assert/strict'
import { test } from 'node:test'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'
import { displayEventInZone, eventZone, storageDateForWalk, storedEvent, wallInstant } from '../src/ui/utils/calendarTimeZone.ts'
import { eventSliceOnDay, originalEndTime } from '../src/ui/utils/eventDay.ts'
import { googleCalendarDraft } from '../src/ui/utils/googleCalendar.ts'
import { eventText } from '../src/ui/utils/eventShare.ts'

const ny = 'America/New_York'
const base: CalendarEvent = Object.freeze({ id: 's-1', title: '면접', date: '2027-01-01', startTime: '10:00', endTime: '11:00', layer: 'focus', spoons: 1, icon: 'event', notes: '' })
function draft(event: CalendarEvent) {
  const value = googleCalendarDraft(event)
  assert.ok(value && 'url' in value)
  return { params: new URL(value.url).searchParams, defaultEnd: value.defaultEnd }
}

test('서울 원본은 불변이며 뉴욕에서는 전년도 마지막 날의 카드에만 표시한다', () => {
  const shown = displayEventInZone(base, ny)
  assert.equal(shown.date, '2026-12-31')
  assert.equal(shown.startTime, '20:00')
  assert.equal(shown.endTime, '21:00')
  assert.equal(eventSliceOnDay(shown, '2027-01-01'), null)
  assert.equal(eventSliceOnDay(shown, '2026-12-31')?.startMinute, 1200)
  assert.equal(storedEvent(shown), base)
  assert.equal(displayEventInZone(shown, 'Asia/Seoul'), base)
  assert.equal(displayEventInZone(shown, ny), shown)
  assert.equal(displayEventInZone(shown, 'Europe/London').startTime, '01:00')
  assert.match(eventText(shown), /2026-12-31 20:00 ~ 21:00 \(America\/New_York\)/)
  const { params } = draft(shown)
  assert.equal(params.get('stz'), ny)
  assert.equal(params.get('etz'), ny)
  assert.equal(params.get('dates'), '20270101T010000Z/20270101T020000Z')
  assert.equal(params.get('dates'), draft(base).params.get('dates'))
})

test('서울의 같은 시각도 뉴욕 여름에는 한 시간 늦고, 현지 자정을 넘으면 양일에 나눈다', () => {
  const summer = displayEventInZone({ ...base, date: '2027-07-01' }, ny)
  assert.equal(summer.startTime, '21:00')
  const midnight = displayEventInZone({ ...base, startTime: '13:30', sourceEndTime: '14:30' }, ny)
  assert.equal(midnight.endDate, '2027-01-01')
  assert.equal(eventSliceOnDay(midnight, '2026-12-31')?.endMinute, 1440)
  assert.equal(eventSliceOnDay(midnight, '2027-01-01')?.endMinute, 30)
  assert.equal(storageDateForWalk('2026-12-31', 'America/Los_Angeles'), '2027-01-01')
})

test('뉴욕 봄 전환: 종료 미정의 한 시간은 현지 01:30에서 03:30으로 이어진다', () => {
  const shown = displayEventInZone({ ...base, date: '2027-03-14', startTime: '15:30', sourceEndTime: null }, ny)
  assert.equal(shown.startTime, '01:30')
  assert.equal(originalEndTime(shown), null)
  assert.equal(draft(shown).defaultEnd, '2027-03-14 03:30')
  assert.equal(draft(shown).params.get('dates'), '20270314T063000Z/20270314T073000Z')
  assert.equal(wallInstant('2027-03-14', '02:30', ny), null)
})

test('뉴욕 가을 전환: 반복되는 현지 시각을 서울 원본의 서로 다른 UTC 시각으로 유지한다', () => {
  const shown = displayEventInZone({ ...base, date: '2027-11-07', startTime: '14:30', endTime: '15:30' }, ny)
  assert.equal(shown.startTime, '01:30')
  assert.equal(shown.endTime, '01:30')
  assert.equal(wallInstant('2027-11-07', '01:30', ny), null)
  assert.equal(draft(shown).params.get('dates'), '20271107T053000Z/20271107T063000Z')
})

test('종일과 공휴일의 날짜는 이동하지 않고 UTC 변환은 서울 기준으로만 수행한다', () => {
  const allDay = { ...base, isAllDay: true }
  assert.equal(displayEventInZone(allDay, ny), allDay)
  assert.equal(draft(allDay).params.get('dates'), '20270101/20270102')
  assert.equal(eventZone(displayEventInZone({ ...base, isHoliday: true }, ny)), 'Asia/Seoul')
  assert.equal(wallInstant('2027-01-01', '09:00', ny), Date.parse('2027-01-01T14:00Z'))
  assert.equal(wallInstant('2027-07-01', '09:00', ny), Date.parse('2027-07-01T13:00Z'))
})
