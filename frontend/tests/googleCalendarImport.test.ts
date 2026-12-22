import { test } from 'node:test'
import assert from 'node:assert/strict'
import { GoogleCalendarAccessError, googleRange, googleRow, readGoogleMonth } from '../src/review/googleCalendar.ts'

test('월말과 연말의 서울 기준 범위', () => {
  assert.deepEqual(googleRange('2026-12'), { timeMin: '2026-12-01T00:00:00+09:00', timeMax: '2027-01-01T00:00:00+09:00' })
  assert.throws(() => googleRange('2026-13'))
  assert.deepEqual(googleRange('2027-03', '2028-02'), { timeMin: '2027-03-01T00:00:00+09:00', timeMax: '2028-03-01T00:00:00+09:00' })
  for (const [from, to] of [['2027-03', '2028-03'], ['2026-12', '2026-11'], ['2027-03', '2027-13'],
    ['1899-12', '1900-01'], ['2999-12', '3000-01'], ['2027-01', '']]) {
    assert.throws(() => googleRange(from, to))
  }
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
  assert.equal(googleRow({ ...whole, start: { date: '2027-02-29' } }, ''), null)
  assert.equal(googleRow({ ...whole, end: { date: '2029-03-01' } }, ''), null)
  assert.equal(googleRow({ ...whole, iCalUID: 'bad\u0001uid' }, ''), null)
})

test('긴 제목의 원문은 메모에 남기고 유니코드 글자가 잘리지 않도록 길이를 제한한다', () => {
  const summary = '🌙'.repeat(51)
  const row = googleRow({ ...whole, summary, description: '이어서 설명' }, '')!
  assert.equal([...row.title].length, 50)
  assert.equal(row.memo, summary + '\n\n이어서 설명')
  const long = googleRow({ ...whole, description: '가' + '🌙'.repeat(1000), location: '나' + '🌙'.repeat(150) }, '')!
  assert.ok(long.memo!.length <= 2000 && long.address!.length <= 300)
  assert.doesNotMatch(long.memo! + long.address!, /\p{Cs}/u)
  assert.equal(googleRow({ ...whole, summary: '\u3164\u2800' }, '기본')?.title, '기본')
})

test('시간 일정은 서울 시간으로 변환하고 메모는 일반 텍스트로만 옮긴다. 참석자와 첨부 정보는 제외한다', () => {
  const event = { ...whole, description: '<div>시작 &amp; 질문</div>끝<br>다음<img src="https://invalid.example/pixel">',
    location: '  교육장  ', hangoutLink: 'https://meet.google.com/abc-defg-hij', colorId: '3',
    attendees: [{ email: 'attendee@example.com' }], attachments: [{ title: '문서' }],
    reminders: { useDefault: false, overrides: [{ method: 'email', minutes: 30 }, { method: 'popup', minutes: 7 },
      { method: 'popup', minutes: 60 }, { method: 'popup', minutes: 10 }] },
    start: { dateTime: '2027-01-01T15:00:00Z' }, end: { dateTime: '2027-01-02T14:59:00Z' } }
  assert.deepEqual(googleRow(event, ''), { uid: whole.iCalUID, title: whole.summary, date: '2027-01-02', endDate: '2027-01-02',
    startTime: '00:00', endTime: '23:59', allDay: false, memo: '시작 & 질문\n끝\n다음', address: '교육장',
    meetingUrl: event.hangoutLink, eventColor: 'purple', remindMinutes: 10 })
  assert.equal(googleRow({ ...event, start: { dateTime: '2027-01-01T15:00:00' } }, ''), null)
})

test('메모의 태그 조각이나 인코딩된 태그가 결합돼도 실행 가능한 태그를 만들지 않는다', () => {
  const description = '2 < 3 &amp; 7 > 4<br>앞<scr<b>ipt>예시</scr</b>ipt>뒤 &lt;img src=x&gt;'
  const memo = googleRow({ ...whole, description }, '')!.memo!
  assert.ok(memo.startsWith('2 < 3 & 7 > 4\n앞'))
  assert.ok(memo.includes('예시'))
  assert.doesNotMatch(memo, /<[a-z/!?]/i)
})

test('회의 링크는 안전한 HTTPS 영상 주소만 옮기고 지원하지 않는 옵션만 제외한다', () => {
  const bad = { ...whole, colorId: 'unknown', reminders: { useDefault: true, overrides: [{ method: 'popup', minutes: 5 }] } }
  for (const hangoutLink of ['http://meet.example.com', 'https://name@meet.example.com', 'https://meet.example.com/a b',
    'https://bad..example.com/a', 'https://meet.example.com/[id]', 'https://meet.example.com/abc#one#two',
    'https://meet.example.com/%zz', 'https://meet.example.com/?key={example}', 'https://meet.example.com/#a|b',
    'https://meet.example.com/' + 'a'.repeat(2048), 'javascript:void(0)']) {
    assert.deepEqual(googleRow({ ...bad, hangoutLink }, ''), googleRow(whole, ''))
  }
  const video = 'https://meet.example.com/room?ref=event'
  const conferenceData = { entryPoints: [{ entryPointType: 'phone', uri: 'tel:12345' }, { entryPointType: 'video', uri: video }] }
  assert.equal(googleRow({ ...bad, conferenceData }, '')?.meetingUrl, video)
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
    assert.equal(url.searchParams.get('timeMin'), '2028-02-01T00:00:00+09:00')
    assert.equal(url.searchParams.get('timeMax'), '2028-06-01T00:00:00+09:00')
    const fields = url.searchParams.get('fields')!
    for (const field of ['description', 'location', 'hangoutLink', 'entryPoints', 'colorId', 'reminders', 'defaultReminders']) {
      assert.ok(fields.includes(field), field)
    }
    assert.doesNotMatch(fields, /organizer|attendees|attachments|creator|privateExtendedProperty/)
    if (++count === 1) return Response.json({ nextPageToken: 'two', defaultReminders: [{ method: 'popup', minutes: 30 }],
      items: [{ ...whole, reminders: { useDefault: true } }] })
    if (count === 2) {
      assert.equal(url.searchParams.get('pageToken'), 'two')
      return Response.json({ defaultReminders: [{ method: 'popup', minutes: 10 }],
        items: [{ ...whole, id: 'n2', reminders: { useDefault: false } }] })
    }
    return new Response('', { status: 403 })
  })
  const read = () => readGoogleMonth('2028-02', 'fixture', new AbortController().signal, '2028-05')
  assert.deepEqual((await read()).map(event => googleRow(event, '')?.remindMinutes), [30, undefined])
  await assert.rejects(read, GoogleCalendarAccessError)
})

test('500건은 허용하고 다음 페이지가 상한을 넘거나 실패하면 부분 자료를 반환하지 않는다', async t => {
  const first = Array.from({ length: 500 }, (_, i) => ({ ...whole, id: String(i) }))
  let second: Response | undefined
  t.mock.method(globalThis, 'fetch', async (path: string) => new URL(path).searchParams.has('pageToken')
    ? second! : Response.json({ items: first, nextPageToken: second ? 'next' : undefined }))
  const read = () => readGoogleMonth('2028-02', 'fixture', new AbortController().signal)
  assert.equal((await read()).length, 500)
  second = Response.json({ items: [whole] })
  await assert.rejects(read, RangeError)
  second = new Response(null, { status: 503 })
  await assert.rejects(read)
})
