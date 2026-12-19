import test from 'node:test'
import assert from 'node:assert/strict'
import { parseIcsBytes, parseIcs, writeIcs, escapeIcsText, foldIcsLine, MAX_ICS_BYTES } from '../src/review/ics.ts'
const base = { allDay:true, uid:'안전@test', title:'여행', date:'2028-02-28', endDate:'2028-02-29', startTime:'00:00', endTime:'23:59' }
const doc = (event: string) => `BEGIN:VCALENDAR\r\nVERSION:2.0\r\n${event}\r\nEND:VCALENDAR\r\n`
const ev = (props: string, uid='entry') => `BEGIN:VEVENT\r\nUID:${uid}\r\nSUMMARY:약속\r\n${props}\r\nEND:VEVENT`
const start = 'DTSTART;VALUE=DATE:20280229'
test('exclusive all-day end crosses leap day; omitted end means one date', () => {
  const text = writeIcs([base]); assert.match(text, /DTEND;VALUE=DATE:20280301/); assert.deepEqual(parseIcs(text), [base]); assert.equal(parseIcs(doc(ev(start)))[0].endDate, '2028-02-29')
})
test('UTC / explicit Seoul date-time conversion, no-end and legacy end at midnight', () => {
  const row = parseIcs(doc(ev('DTSTART:20261031T150000Z\r\nDTEND;TZID=Asia/Seoul:20261101T010000')))[0]
  assert.equal(row.startTime, '00:00'); assert.equal(row.date,'2026-11-01'); assert.equal(row.endTime,'01:00')
  assert.deepEqual(parseIcs(writeIcs([row])), [row]); assert.equal(parseIcs(doc(ev('DTSTART;TZID=Asia/Seoul:20261101T010000')))[0].endTime, null)
  const old = writeIcs([{...base, allDay:false, date:'2026-12-01', endDate:null, startTime:'22:00', endTime:'00:00'}]); assert.match(old, /DTEND:20261201T150000Z/)
})
test('RFC text escaping and UTF-8 folding cannot emit injected properties or split a character', () => {
  const title = '𠮷'.repeat(21) + '\\; 오늘,\nEND:VEVENT'; const text = writeIcs([{...base,title}]); assert.match(text, /\r\n /)
  for (const line of text.split('\r\n')) assert.ok(Buffer.byteLength(line) <= 75)
  assert.equal(parseIcs(text)[0].title, title); assert.equal(escapeIcsText('A\r\nB'), 'A\\nB'); assert.throws(() => escapeIcsText('\u0000'))
  assert.equal(foldIcsLine('a'.repeat(75)+'가'), 'a'.repeat(75)+'\r\n 가'); assert.deepEqual(parseIcs(text.replace(/\r\n /g,'\r\n\t')), parseIcs(text))
})
test('rejects non-representable events without a partial result', () => {
  const bad = ['RRULE:FREQ=DAILY','EXDATE:20260515T010000Z','RDATE:20260515T010000Z','RECURRENCE-ID:1','DESCRIPTION:private','ORGANIZER:mailto:a@b','BEGIN:VALARM','ATTACH:https://example.invalid','DURATION:PT1H','SUMMARY:duplicate']
  for (const prop of bad) assert.throws(() => parseIcs(doc(ev(start,'good')+'\r\n'+ev(start+'\r\n'+prop))))
  for (const date of ['DTSTART;TZID=Europe/Paris:20260515T100000','DTSTART:20260515T100000','DTSTART:20260515T100001Z','DTSTART;VALUE=DATE:20260229',start+'\r\nDTEND;VALUE=DATE:20280229',start+'\r\nDTEND:20280302T100000Z']) assert.throws(() => parseIcs(doc(ev(date))))
  assert.throws(() => parseIcs(doc('BEGIN:VTIMEZONE\r\nEND:VTIMEZONE\r\n'+ev(start))))
})
test('enforces calendar boundaries, count, bytes, duration and distinct contents of one UID', () => {
  for (const source of [doc(ev(start)).repeat(2), doc(ev(start)).replace('END:VEVENT',''), doc(ev(start)).replace('VERSION:2.0','VERSION:1.0'), 'a'.repeat(MAX_ICS_BYTES+1), doc(Array(101).fill(ev(start)).join('\r\n')), doc(ev(start)+'\r\n'+ev(start).replace('약속','다른 일정')), doc(ev('DTSTART;VALUE=DATE:20260101\r\nDTEND;VALUE=DATE:20270103'))]) assert.throws(() => parseIcs(source))
  assert.equal(parseIcs(doc(Array(100).fill(ev(start)).join('\r\n'))).length,100)
})
test('reads a multibyte code point folded between octets; rejects corrupt UTF-8', () => {
  const original = Buffer.from(doc(ev(start))), pos = original.indexOf(Buffer.from('약속')) + 1
  const folded = Buffer.concat([original.subarray(0,pos), Buffer.from('\r\n '), original.subarray(pos)])
  assert.equal(parseIcsBytes(folded)[0].title,'약속'); assert.throws(() => parseIcsBytes(Uint8Array.of(0xff)), /UTF-8/)
})
test('00:00~23:59 시간 일정은 DATE-TIME으로 왕복하고 날짜 일정과 구분된다', () => {
  const [row] = parseIcs(doc(ev('DTSTART;TZID=Asia/Seoul:20261001T000000\r\nDTEND;TZID=Asia/Seoul:20261001T235900')))
  assert.equal(row.allDay, false)
  const text = writeIcs([row])
  assert.match(text, /DTEND:20261001T145900Z/)
  assert.deepEqual(parseIcs(text), [row])
  assert.equal(parseIcs(doc(ev(start)))[0].allDay, true)
})
