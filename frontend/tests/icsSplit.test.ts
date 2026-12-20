import assert from 'node:assert/strict'
import { test } from 'node:test'
import { MAX_ICS_BYTES, MAX_ICS_EVENTS, parseIcs, splitIcs, writeIcs, type IcsRow } from '../src/review/ics.ts'

const row = (i: number, uid = `u${i}`): IcsRow => ({ uid, allDay: false, title: '가'.repeat(50), date: '2027-02-01', endDate: '2027-02-01', startTime: '10:00', endTime: '11:00' })

test('내보낸 일정이 가져오기 한도를 넘으면 다시 읽을 수 있는 파일들로 나눈다', () => {
  const rows = Array.from({ length: 250 }, (_, i) => row(i))
  const parts = splitIcs(rows, 0)
  assert.deepEqual(parts.map(p => p.count), [100, 100, 50])
  assert.deepEqual(parts.flatMap(p => parseIcs(p.text)), rows)
  assert.equal(splitIcs(rows.slice(0, MAX_ICS_EVENTS), 0)[0].text, writeIcs(rows.slice(0, MAX_ICS_EVENTS), 0))
})

test('건수가 적어도 파일 크기 한도를 넘기지 않는다', () => {
  // 화면이 만드는 UID보다 긴 값으로 크기 경계를 만든다
  const rows = Array.from({ length: 100 }, (_, i) => row(i, `${i}-${'x'.repeat(3000)}`))
  const parts = splitIcs(rows, 0)
  assert.ok(parts.length > 1)
  assert.equal(parts.reduce((n, p) => n + p.count, 0), 100)
  for (const part of parts) assert.ok(new TextEncoder().encode(part.text).length <= MAX_ICS_BYTES)
})
