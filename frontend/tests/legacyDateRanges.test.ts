import assert from 'node:assert/strict'
import { test } from 'node:test'
import { inMonthView, schedulesOn, showsOn, timeRange } from '../src/dates.ts'

test('월·해를 건너는 중간/마지막 날짜에 같은 원본 한 건을 표시한다', () => {
  const range = { id: 1, date: '2026-12-30', endDate: '2027-02-01', startTime: '22:00', endTime: '07:00' }
  for (const day of ['2026-12-30', '2027-01-17', '2027-02-01']) {
    const entries = schedulesOn([range], day)
    assert.equal(entries.length, 1)
    assert.equal(entries[0].schedule, range)
    assert.equal(entries[0].continued, day !== range.date)
  }
  assert.equal(timeRange(range), '2026-12-30 22:00 ~ 2027-02-01 07:00')
  assert.equal(inMonthView(range, '2027-01'), true)
  assert.equal(inMonthView(range, '2027-03'), false)
  assert.equal(showsOn(range, '2027-02-02'), false)
  const midnight = { ...range, endTime: '00:00' }
  assert.equal(showsOn(midnight, '2027-01-31'), true)
  assert.equal(showsOn(midnight, '2027-02-01'), false)
  assert.equal(inMonthView(midnight, '2027-02'), false)
  assert.equal(showsOn({ ...range, startTime: '00:00', endTime: '23:59' }, '2027-02-01'), true)
})
