import { test } from 'node:test'
import assert from 'node:assert/strict'
import { GoogleCalendarAccessError, googleRange, googleRow, readGoogleMonth } from '../src/review/googleCalendar.ts'

test('월말과 연말의 서울 기준 범위', () => {
  assert.deepEqual(googleRange('2026-12'), { timeMin: '2026-12-01T00:00:00+09:00', timeMax: '2027-01-01T00:00:00+09:00' })
  assert.throws(() => googleRange('2026-13'))
})

const whole = { id: 'n1', iCalUID: 'fixture@local', summary: '휴가', start: { date: '2028-02-28' }, end: { date: '2028-03-01' } }

test('윤일 포함 종일 일정의 배타적 종료일과 반복 회차 중복 방지', () => {
  const row = googleRow(whole, '대체')
  assert.equal(row?.endDate, '2028-02-29')
  assert.equal(row?.allDay, true)
  assert.equal(row?.uid, whole.iCalUID)
  const series = { ...whole, recurringEventId: 's' }
  assert.notEqual(googleRow(series, '')?.uid, googleRow({ ...series, id: 'n2' }, '')?.uid)
  assert.equal(googleRow(whole, '')?.uid, googleRow(whole, '')?.uid)
  assert.equal(googleRow({ ...whole, status: 'cancelled' }, ''), null)
  assert.equal(googleRow({ ...whole, summary: '가'.repeat(51) }, ''), null)
})

test('시간 일정은 서울 시간으로 변환하며 허용한 필드만 전송한다', () => {
  const event = { ...whole, description: 'private', start: { dateTime: '2027-01-01T15:00:00Z' }, end: { dateTime: '2027-01-02T14:59:00Z' } }
  assert.deepEqual(googleRow(event, ''), { uid: whole.iCalUID, title: whole.summary, date: '2027-01-02', endDate: '2027-01-02',
    startTime: '00:00', endTime: '23:59', allDay: false })
  assert.equal(googleRow({ ...event, start: { dateTime: '2027-01-01T15:00:00' } }, ''), null)
})

test('읽기 요청은 기본 캘린더만 조회하고 다음 페이지까지 읽으며 오류 시 일부 결과를 반환하지 않는다', async t => {
  let count = 0
  t.mock.method(globalThis, 'fetch', async (path: string, options: RequestInit) => {
    const url = new URL(path)
    assert.equal(url.origin + url.pathname, 'https://www.googleapis.com/calendar/v3/calendars/primary/events')
    assert.equal(url.searchParams.has('access_token'), false)
    assert.equal(options.redirect, 'error')
    assert.equal(options.credentials, 'omit')
    assert.equal(url.searchParams.get('singleEvents'), 'true')
    if (++count === 1) return Response.json({ nextPageToken: 'two', items: [whole] })
    if (count === 2) {
      assert.equal(url.searchParams.get('pageToken'), 'two')
      return Response.json({ items: [{ ...whole, id: 'n2' }] })
    }
    return new Response('', { status: 403 })
  })
  const read = () => readGoogleMonth('2028-02', 'fixture', new AbortController().signal)
  assert.equal((await read()).length, 2)
  await assert.rejects(read, GoogleCalendarAccessError)
})
