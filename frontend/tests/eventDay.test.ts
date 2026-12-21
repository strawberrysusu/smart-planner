// 이 파일 한눈에 보기: eventDay.test.ts
// 11일 밤부터 13일 아침까지 이어지는 일정이 어느 날짜에 얼마씩 보이는지 확인해요.
// 달력 화면을 직접 띄우지 않고 ../src/ui/utils/eventDay.ts의 계산을 불러요.
// assert.equal은 값이나 같은 객체인지 확인해요. assert.deepEqual은 여러 날짜의 시각을 담은 배열 안까지 비교해요.

import assert from 'node:assert/strict'
import { test } from 'node:test'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'
import { eventsForDay, eventSliceOnDay, matchesOccupiedDate, minuteClock, slicesForDay, spoonsForSlice } from '../src/ui/utils/eventDay.ts'

// Object.freeze는 공통 자료의 바깥 속성이 우연히 바뀌는 걸 막아요. ...base로 복사하면 한 조건만 바꾼 예시를 만들 수 있어요.
const base: CalendarEvent = Object.freeze({ id: 'p7', title: '휴가', date: '2026-12-11', endDate: '2026-12-13', startTime: '22:00', endTime: '07:00', layer: 'focus', spoons: 82.5, notes: 'https://example.test/', icon: 'work', colorLabel: 'slate-blue' })
const day = (n: number) => '2026-12-' + n
// 분 단위로 계산한 구간을 '22:00'처럼 읽기 편한 한 쌍으로 바꿔요. 해당 날짜에 구간이 없으면 null이 그대로 돌아와요.
const points = (event: CalendarEvent, iso: string) => {
  const slice = eventSliceOnDay(event, iso)
  return slice && [slice.startMinute, slice.endMinute].map(minuteClock)
}

test('종일은 양 끝 포함, 원본 객체/색/링크/ID 그대로, 다음 날은 제외', () => {
  const ev = Object.freeze({ ...base, isAllDay: true })
  for (const n of [11, 12, 13]) {
    assert.deepEqual(points(ev, day(n)), ['00:00', '24:00'])
    // 같은 원본을 돌려주는지까지 확인해요. 겉보기에는 똑같아도 매일 다른 복사본을 만들면 이 비교는 실패해요.
    assert.equal(eventsForDay([ev], day(n))[0], ev)
    assert.equal(spoonsForSlice(eventSliceOnDay(ev, day(n))!), 0)
  }
  assert.deepEqual(eventsForDay([ev], day(14)), [])
})

// 11일 2시간, 12일 24시간, 13일 7시간이에요. 각 날짜의 스푼을 합치면 원래 82.5가 되어야 해요.
test('시간 일정은 첫날·중간날·종료일 클립 및 00:00 종료일 제외', () => {
  assert.deepEqual([11, 12, 13].map(n => points(base, day(n))), [['22:00','24:00'], ['00:00','24:00'], ['00:00','07:00']])
  assert.equal(eventSliceOnDay({ ...base, endTime: '00:00' }, day(13)), null)
  assert.deepEqual([11,12,13].map(n => spoonsForSlice(eventSliceOnDay(base, day(n))!)), [5,60,17.5])
})

// 종료 미정이면 화면의 임시 끝 시각 때문에 다음 날 일정이 생기지 않아야 해요.
test('새해를 넘긴 기존 밤샘, 자정 종료, 종료 미정(표시 fallback 무시)', () => {
  const overnight = { ...base, date: '2026-12-31', endDate: null }
  assert.deepEqual(points(overnight, '2027-01-01'), ['00:00','07:00'])
  assert.equal(points({ ...overnight, endTime: '00:00' }, '2027-01-01'), null)
  assert.deepEqual(points({ ...overnight, sourceEndTime: null, startTime: '23:59', endTime:'23:55' }, '2026-12-31'), ['23:59','24:00'])
  assert.equal(points({ ...overnight, sourceEndTime: null }, '2027-01-01'), null)
})

test('중간날 ISO/한국어 날짜 검색 및 장기 일정/윤일을 날짜별 복제 없이 처리', () => {
  assert.ok(matchesOccupiedDate(base, day(12)))
  assert.ok(matchesOccupiedDate(base, '12월 12일'))
  assert.equal(matchesOccupiedDate({ ...base, endTime: '00:00' }, '12월 13일'), false)
  // 검색 계산만 따로 확인하려 아주 긴 입력을 만들었어요. 이런 기간을 실제 입력 창에서 저장할 수 있다는 뜻은 아니에요.
  // 2100년에는 2월 29일이 없으니 연도까지 지정한 경우와 매년의 월·일만 검색한 경우 결과가 달라져요.
  const long = { ...base, date: '2096-03-01', endDate: '2999-12-31' }
  assert.ok(matchesOccupiedDate(long, '2월 29일'))
  assert.equal(matchesOccupiedDate(long, '2100-02-29'), false)
  assert.ok(eventSliceOnDay(long, '2700-05-01'))
  assert.deepEqual(slicesForDay([base, { ...base, id: 'later', date:day(12), startTime:'01:00' }], day(12)).map(s=>s.event.id), ['p7','later'])
})

// 소수 오차를 줄이려고 각 날짜 값을 10배 해 정수로 더해요. reduce는 앞의 합계에 다음 날 수치를 계속 더하는 함수예요.
test('회복 스푼도 날별 소수점 배분 뒤 총량 보존', () => {
  const ev = { ...base, spoons: -2.5 }
  assert.equal([11,12,13].reduce((sum,n) => sum + Math.round(10 * spoonsForSlice(eventSliceOnDay(ev, day(n))!)),0), -25)
})

test('연월 검색은 지난달 종일과 야간의 점유를 포함하되 월초 자정 종료는 제외한다', () => {
  const span = { ...base, date: '2026-12-31', endDate: '2027-01-01' }
  assert.ok(matchesOccupiedDate({ ...span, isAllDay: true }, '2027-01'))
  assert.ok(matchesOccupiedDate(span, '2027-01'))
  assert.equal(matchesOccupiedDate({ ...span, endTime: '00:00' }, '2027-01'), false)
  assert.equal(matchesOccupiedDate(span, '2027-02'), false)
  assert.equal(matchesOccupiedDate(span, '2026-13'), false)
})
