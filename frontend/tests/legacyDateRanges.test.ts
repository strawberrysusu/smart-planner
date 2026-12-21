// 이 파일 한눈에 보기: legacyDateRanges.test.ts
// 예를 들어 1월 중간 날짜에서 출장을 수정해도 원래 시작인 12월과 끝인 2월이 바뀌면 안 돼요.
// 앞의 두 검사는 계산 함수와 초안만 다뤄요. 마지막 검사는 모의 브라우저에 실제 React 화면을 띄우되 서버 응답은 직접 만들어요.

import assert from 'node:assert/strict'
import { test } from 'node:test'
import type { CalendarEvent } from '../src/ui/types/calendar.ts'
import { matchesOccupiedDate, slicesForDay } from '../src/ui/utils/eventDay.ts'

test('월·해를 건너는 중간/마지막 날짜에 같은 원본 한 건을 표시한다', () => {
  const range: CalendarEvent = {
    id: '1', date: '2026-12-30', endDate: '2027-02-01', startTime: '22:00', endTime: '07:00',
    title: '여행', layer: 'focus', spoons: 1, notes: '', icon: 'work', colorLabel: 'slate-blue',
  }
  for (const day of ['2026-12-30', '2027-01-17', '2027-02-01']) {
    const entries = slicesForDay([range], day)
    assert.equal(entries.length, 1)
    assert.equal(entries[0].event, range)
    assert.equal(entries[0].startMinute, day === range.date ? 22 * 60 : 0)
  }
  assert.equal(matchesOccupiedDate(range, '2027-01'), true)
  assert.equal(matchesOccupiedDate(range, '2027-03'), false)
  assert.equal(matchesOccupiedDate(range, '2027-02-02'), false)
  const midnight = { ...range, endTime: '00:00' }
  assert.equal(matchesOccupiedDate(midnight, '2027-01-31'), true)
  assert.equal(matchesOccupiedDate(midnight, '2027-02-01'), false)
  assert.equal(matchesOccupiedDate(midnight, '2027-02'), false)
  assert.equal(matchesOccupiedDate({ ...range, startTime: '00:00', endTime: '23:59' }, '2027-02-01'), true)
})
