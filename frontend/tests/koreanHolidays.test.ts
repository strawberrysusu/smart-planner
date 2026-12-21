import assert from 'node:assert/strict'
import { test } from 'node:test'
import { getCalendarDay } from '../src/holidayStore.ts'
import { seoulToday } from '../src/koreaTime.ts'

const holidayDates = {
  2025: `01-01 01-27 01-28 01-29 01-30 03-01 03-03 05-05 05-06 06-03 06-06
         08-15 10-03 10-05 10-06 10-07 10-08 10-09 12-25`,
  2026: `01-01 02-16 02-17 02-18 03-01 03-02 05-01 05-05 05-24 05-25 06-03 06-06
         07-17 08-15 08-17 09-24 09-25 09-26 10-03 10-05 10-09 12-25`,
  2027: `01-01 02-06 02-07 02-08 02-09 03-01 05-01 05-03 05-05 05-13 06-06 07-17
         07-19 08-15 08-16 09-14 09-15 09-16 10-03 10-04 10-09 10-11 12-25 12-27`,
}

for (const [year, dates] of Object.entries(holidayDates)) {
  test(`${year}년의 모든 날짜: 주말·공휴일·평일, 공휴일 표시 켜기와 끄기`, () => {
    const holidays = new Set(dates.split(/\s+/))
    const day = new Date(`${year}-01-01T00:00:00Z`)
    for (; day.getUTCFullYear() === Number(year); day.setUTCDate(day.getUTCDate() + 1)) {
      const iso = day.toISOString().slice(0, 10)
      const weekend = [0, 6].includes(day.getUTCDay())
      const named = holidays.has(iso.slice(5))
      const actual = getCalendarDay(iso)
      assert.equal(actual.isWeekend, weekend, iso)
      if (named) assert.ok(actual.holiday?.trim(), `${iso}: 공휴일 이름 누락`)
      else assert.equal(actual.holiday, null, iso)
      assert.equal(actual.isRed, weekend || named, iso)
      assert.deepEqual(getCalendarDay(iso, true), actual, iso)
      assert.deepEqual(getCalendarDay(iso, false), { isWeekend: weekend, isSaturday: day.getUTCDay() === 6, holiday: null, isRed: weekend }, iso)
    }
  })
}

function expectHoliday(iso: string, ...names: RegExp[]) {
  const name = getCalendarDay(iso).holiday
  assert.ok(name, `${iso}: 공휴일 이름 누락`)
  for (const pattern of names) assert.match(name, pattern, `${iso}: ${name}`)
}

test('2025년의 일회성 임시공휴일·선거와 2026년부터 바뀐 노동절·제헌절을 소급하지 않는다', () => {
  expectHoliday('2025-01-27', /임시공휴일/)
  expectHoliday('2025-06-03', /대통령.*선거|대선/)
  expectHoliday('2026-06-03', /지방선거/)
  for (const iso of ['2025-05-01', '2025-07-17', '2026-05-29', '2027-06-03']) {
    assert.deepEqual(getCalendarDay(iso), { isWeekend: false, isSaturday: false, holiday: null, isRed: false }, iso)
  }
  for (const year of [2026, 2027]) {
    expectHoliday(`${year}-05-01`, /노동절/)
    expectHoliday(`${year}-07-17`, /제헌절/)
  }
  expectHoliday('2027-05-03', /대체/)
  expectHoliday('2027-07-19', /대체/)
})

test('음력 명절 3일과 대체공휴일을 구분하고, 2025-05-05에는 두 공휴일 이름을 남긴다', () => {
  for (const [month, firstDay] of [['2025-01', 28], ['2026-02', 16], ['2027-02', 6]] as const) {
    for (let i = 0; i < 3; i++) expectHoliday(`${month}-${String(firstDay + i).padStart(2, '0')}`, /설/)
  }
  for (const [month, firstDay] of [['2025-10', 5], ['2026-09', 24], ['2027-09', 14]] as const) {
    for (let i = 0; i < 3; i++) expectHoliday(`${month}-${String(firstDay + i).padStart(2, '0')}`, /추석/)
  }
  expectHoliday('2025-05-05', /어린이날/, /부처님\s*오신\s*날/)
  for (const iso of ['2025-05-06', '2025-10-08', '2026-05-25', '2027-02-09', '2027-12-27']) {
    expectHoliday(iso, /대체/)
  }
  for (const iso of ['2025-05-07', '2026-09-28', '2026-06-08', '2027-06-07']) {
    assert.equal(getCalendarDay(iso).isRed, false, iso)
  }
})

test('연말 한국 자정과 주말 경계는 기기의 시간대에 따라 바뀌지 않는다', () => {
  const previous = process.env.TZ
  try {
    for (const zone of ['Pacific/Honolulu', 'Asia/Seoul', 'Pacific/Kiritimati']) {
      process.env.TZ = zone
      const before = seoulToday(new Date('2026-12-31T14:59:59.999Z'))
      const after = seoulToday(new Date('2026-12-31T15:00:00.000Z'))
      assert.deepEqual([before, after], ['2026-12-31', '2027-01-01'], zone)
      assert.equal(getCalendarDay(before).isRed, false, zone)
      expectHoliday(after, /신정|새해|1월\s*1일/)
      assert.deepEqual([after, '2027-01-02', '2027-01-03', '2027-01-04']
        .map(iso => getCalendarDay(iso).isWeekend), [false, true, true, false], zone)
    }
  } finally {
    if (previous === undefined) delete process.env.TZ
    else process.env.TZ = previous
  }
})
