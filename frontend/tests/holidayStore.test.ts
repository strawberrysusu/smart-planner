import assert from 'node:assert/strict'
import { afterEach, test } from 'node:test'
import {
  calendarDateTone,
  dateToneClass,
  ensureHolidayYear,
  getCalendarDay,
  getHolidayInfo,
  resetHolidayStoreForTest,
} from '../src/holidayStore.ts'
import { updatePreference } from '../src/settingsPreferences.ts'

const realFetch = globalThis.fetch

afterEach(() => {
  globalThis.fetch = realFetch
  updatePreference('publicHolidays', 'KR')
  resetHolidayStoreForTest()
})

function answer(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

function calendar(country: string, countryName: string, fromYear: number, toYear: number,
  holidays: Record<string, string>) {
  return { ip: '203.0.113.7', country, countryName, detected: true, fromYear, toYear, holidays }
}

function fakeFetch(route: (url: string) => Response) {
  const sent: string[] = []
  globalThis.fetch = (async (url: string) => {
    sent.push(String(url))
    return route(String(url))
  }) as typeof fetch
  return sent
}

test('서버가 알려 준 미국 공휴일을 그 나라 달력에 적용한다', async () => {
  const sent = fakeFetch(() => answer(calendar('US', 'United States', 2025, 2027, {
    '2026-07-03': 'Independence Day (observed)',
    '2026-07-04': 'Independence Day',
  })))

  await ensureHolidayYear(2026)

  assert.equal(sent.length, 1)
  assert.match(sent[0], /fromYear=2025/)
  assert.match(sent[0], /toYear=2027/)
  assert.deepEqual(getCalendarDay('2026-07-03'), {
    isWeekend: false,
    isSaturday: false,
    holiday: 'Independence Day (observed)',
    isRed: true,
  })
  assert.deepEqual(getCalendarDay('2026-07-04'), {
    isWeekend: true,
    isSaturday: true,
    holiday: 'Independence Day',
    isRed: true,
  })
  assert.deepEqual(getHolidayInfo(), {
    ip: '203.0.113.7', country: 'US', countryName: 'United States', detected: true,
  })
})

test('이미 받은 해는 다시 묻지 않고, 다른 해로 넘기면 앞뒤 해를 이어 받는다', async () => {
  const sent = fakeFetch(url => {
    const fromYear = Number(new URL(url, 'http://localhost').searchParams.get('fromYear'))
    return answer(calendar('US', 'United States', fromYear, fromYear + 2,
      fromYear === 2025
        ? { '2026-07-03': 'Independence Day (observed)' }
        : { '2029-07-04': 'Independence Day' }))
  })

  await ensureHolidayYear(2026)
  await ensureHolidayYear(2026)
  assert.equal(sent.length, 1)

  await ensureHolidayYear(2029)
  assert.equal(sent.length, 2)
  assert.equal(getCalendarDay('2026-07-03').holiday, 'Independence Day (observed)')
  assert.equal(getCalendarDay('2029-07-04').holiday, 'Independence Day')
})

test('서버가 한 번도 답하지 못하면 예전 한국 공휴일 표로 버틴다', async () => {
  fakeFetch(() => answer({ message: '서버에 연결할 수 없습니다.' }, 500))

  await ensureHolidayYear(2026)

  assert.equal(getCalendarDay('2026-05-05').holiday, '어린이날')
  assert.equal(getHolidayInfo(), null)
})

test('서버가 답한 뒤에는 그 나라 표만 쓰고, 나라가 바뀌면 예전 나라 날짜를 지운다', async () => {
  let country = 'KR'
  fakeFetch(() => answer(calendar(country, country === 'KR' ? '대한민국' : '日本', 2025, 2027,
    country === 'KR'
      ? { '2026-03-01': '3·1절', '2026-05-05': '어린이날' }
      : { '2026-05-05': 'こどもの日' })))

  await ensureHolidayYear(2026)
  assert.equal(getCalendarDay('2026-03-01').holiday, '3·1절')

  country = 'JP'
  await ensureHolidayYear(2026, true)

  assert.equal(getCalendarDay('2026-05-05').holiday, 'こどもの日')
  assert.equal(getCalendarDay('2026-03-01').holiday, null)
})

test('공휴일 표시를 끄면 이름은 지우고 주말 색은 남긴다', () => {
  assert.deepEqual(getCalendarDay('2026-12-13', false), {
    isWeekend: true,
    isSaturday: false,
    holiday: null,
    isRed: true,
  })
  assert.deepEqual(getCalendarDay('2026-02-30'), {
    isWeekend: false,
    isSaturday: false,
    holiday: null,
    isRed: false,
  })
})

test('토요일 파란색 설정은 공휴일이 아닌 토요일만 파랗게 바꾼다', () => {
  const saturday = getCalendarDay('2026-12-12')
  const sunday = getCalendarDay('2026-12-13')
  const holidaySaturday: ReturnType<typeof getCalendarDay> = {
    isWeekend: true, isSaturday: true, holiday: '크리스마스', isRed: true,
  }

  assert.deepEqual(calendarDateTone(saturday, false), { isRed: true, isBlue: false })
  assert.deepEqual(calendarDateTone(saturday, true), { isRed: false, isBlue: true })
  assert.deepEqual(calendarDateTone(sunday, true), { isRed: true, isBlue: false })
  assert.deepEqual(calendarDateTone(holidaySaturday, true), { isRed: true, isBlue: false })

  assert.equal(dateToneClass(saturday, false), 'kr-red-date')
  assert.equal(dateToneClass(saturday, true), 'kr-blue-date')
  assert.equal(dateToneClass(saturday, true, true), 'kr-blue-date kr-blue-date-filled')
  assert.equal(dateToneClass(sunday, true), 'kr-red-date')
  assert.equal(dateToneClass(getCalendarDay('2026-12-15'), true), '')
})

test('먼 해로 건너뛴 뒤 그 사이 해를 열면 그해 공휴일을 받는다', async () => {
  const sent = fakeFetch(url => {
    const from = Number(/fromYear=(\d+)/.exec(url)![1])
    return answer(calendar('KR', '대한민국', from, from + 2, { [`${from + 1}-10-09`]: '한글날' }))
  })
  await ensureHolidayYear(2026)
  await ensureHolidayYear(2020)
  await ensureHolidayYear(2024)
  assert.equal(sent.length, 3)
  for (const year of [2020, 2024, 2026]) assert.equal(getCalendarDay(`${year}-10-09`).holiday, '한글날', String(year))
  await ensureHolidayYear(2025)
  assert.equal(sent.length, 3)
})

test('설정에서 고른 나라의 공휴일을 요청하고, 바꾸면 이전 나라의 공휴일은 남기지 않는다', async () => {
  const sent = fakeFetch(url => url.includes('country=JP')
    ? answer(calendar('JP', '日本', 2025, 2027, { '2026-11-23': '勤労感謝の日' }))
    : answer(calendar('KR', '대한민국', 2025, 2027, { '2026-10-09': '한글날' })))
  await ensureHolidayYear(2026)
  assert.match(sent[0], /country=KR/)
  assert.equal(getCalendarDay('2026-10-09').isRed, true)

  updatePreference('publicHolidays', 'JP')
  await ensureHolidayYear(2026, true)
  assert.match(sent[1], /country=JP/)
  assert.equal(getCalendarDay('2026-10-09').holiday, null)
  assert.equal(getCalendarDay('2026-11-23').isRed, true)
})

test('나라를 바꾼 뒤 조회가 실패하면 이전 나라의 공휴일을 숨기고 다음에 다시 받는다', async () => {
  fakeFetch(() => answer(calendar('KR', '대한민국', 2025, 2027, { '2026-10-09': '한글날' })))
  await ensureHolidayYear(2026)
  updatePreference('publicHolidays', 'JP')
  fakeFetch(() => new Response(null, { status: 503 }))
  await ensureHolidayYear(2026, true)
  assert.equal(getCalendarDay('2026-10-09').holiday, null)
  const sent = fakeFetch(() => answer(calendar('JP', '日本', 2025, 2027, { '2026-11-23': '勤労感謝の日' })))
  await ensureHolidayYear(2027)
  assert.equal(sent.length, 1)
  assert.equal(getCalendarDay('2026-11-23').isRed, true)
})

test('나라를 바꾼 뒤 늦게 온 이전 나라의 응답은 쓰지 않는다', async () => {
  let reply: (response: Response) => void = () => {}
  globalThis.fetch = (() => new Promise<Response>(resolve => { reply = resolve })) as typeof fetch
  const waiting = ensureHolidayYear(2026)
  await new Promise(resolve => setTimeout(resolve))
  updatePreference('publicHolidays', 'US')
  reply(answer(calendar('KR', '대한민국', 2025, 2027, { '2026-10-09': '한글날' })))
  await waiting
  assert.equal(getHolidayInfo(), null)
  assert.equal(getCalendarDay('2026-10-09').holiday, null)
})
