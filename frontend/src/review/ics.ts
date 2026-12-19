import { tr } from '../i18n.ts'

export const MAX_ICS_BYTES = 256 * 1024
export const MAX_ICS_EVENTS = 100
export type IcsRow = { uid: string; title: string; date: string; endDate: string | null; startTime: string; endTime: string | null }
const encoder = new TextEncoder()
const dayMs = 86_400_000
const seoul = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Seoul', hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit' })
function fail(message: string): never { throw new Error(message) }

function localClock(ms: number) {
  const p = Object.fromEntries(seoul.formatToParts(ms).map(({ type, value }) => [type, value]))
  return `${p.year}-${p.month}-${p.day}T${p.hour}:${p.minute}:${p.second}`
}

function instant(local: string) {
  const naive = Date.parse(local + 'Z')
  const offsets = new Set([-dayMs, 0, dayMs].map(d => Date.parse(localClock(naive + d) + 'Z') - (naive + d)))
  const matches = [...offsets].map(o => naive - o).filter(ms => localClock(ms) === local)
  if (matches.length !== 1) fail(tr('서울의 과거 시계 변경으로 모호하거나 존재하지 않는 시각입니다.'))
  return matches[0]
}

function dateText(compact: string) {
  if (!/^\d{8}$/.test(compact)) fail(tr('날짜 형식이 올바르지 않습니다.'))
  const iso = `${compact.slice(0, 4)}-${compact.slice(4, 6)}-${compact.slice(6)}`
  const ms = Date.parse(iso + 'T00:00:00Z')
  if (!Number.isFinite(ms) || new Date(ms).toISOString().slice(0, 10) !== iso) fail(tr('존재하지 않는 날짜입니다.'))
  return iso
}

function move(date: string, days: number) { return new Date(Date.parse(date + 'T00:00:00Z') + days * dayMs).toISOString().slice(0, 10) }
function stamp(ms: number) { return new Date(ms).toISOString().replace(/[-:]/g, '').replace(/\.\d{3}Z$/, 'Z') }
function checkText(s: string) {
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u0008\u000b-\u001f\u007f-\u009f]/u.test(s) || /[\uD800-\uDFFF]/u.test(s)) fail(tr('텍스트에 지원하지 않는 제어 문자가 있습니다.'))
}

export function escapeIcsText(s: string) {
  const value = s.replace(/\r\n?/g, '\n'); checkText(value)
  return value.replace(/\\/g, '\\\\').replace(/\n/g, '\\n').replace(/[,;]/g, '\\$&')
}

function unescapeText(s: string) {
  let out = ''
  for (let i = 0; i < s.length; i++) {
    if (s[i] !== '\\') { out += s[i]; continue }

    const c = s[++i]
    if (c === 'n' || c === 'N') out += '\n'
    else if (c === ',' || c === ';' || c === '\\') out += c
    else fail(tr('지원하지 않는 텍스트 이스케이프입니다.'))
  }
  checkText(out); return out
}

export function foldIcsLine(line: string) {
  let out = '', bytes = 0
  for (const ch of line) {
    const size = encoder.encode(ch).length
    if (bytes + size > 75) { out += '\r\n '; bytes = 1 }
    out += ch; bytes += size
  }
  return out
}

export function writeIcs(rows: IcsRow[], now = Date.now()) {
  const lines = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//Smart Planner//Local calendar//KO', 'CALSCALE:GREGORIAN']
  for (const r of rows) {
    lines.push('BEGIN:VEVENT', `UID:${escapeIcsText(r.uid)}`, `DTSTAMP:${stamp(now)}`, `SUMMARY:${escapeIcsText(r.title)}`, 'CLASS:PRIVATE')
    const end = r.endDate ?? r.date
    if (r.startTime === '00:00' && r.endTime === '23:59') {
      lines.push('DTSTART;VALUE=DATE:' + r.date.replaceAll('-', ''), 'DTEND;VALUE=DATE:' + move(end, 1).replaceAll('-', ''))
    } else {
      lines.push('DTSTART:' + stamp(instant(r.date + 'T' + r.startTime + ':00')))
      if (r.endTime) {
        const last = !r.endDate && r.endTime < r.startTime ? move(r.date, 1) : end
        lines.push('DTEND:' + stamp(instant(last + 'T' + r.endTime + ':00')))
      }
    }
    lines.push('END:VEVENT')
  }
  return [...lines, 'END:VCALENDAR'].map(foldIcsLine).join('\r\n') + '\r\n'
}

// 가져오기 한도(건수·크기) 안의 파일들로 나눈다
export function splitIcs(rows: IcsRow[], now = Date.now()) {
  const base = encoder.encode(writeIcs([], now)).length
  const parts: IcsRow[][] = []
  let size = 0
  for (const row of rows) {
    const bytes = encoder.encode(writeIcs([row], now)).length - base
    const part = parts.at(-1)
    if (!part || part.length >= MAX_ICS_EVENTS || size + bytes > MAX_ICS_BYTES) { parts.push([row]); size = base + bytes }
    else { part.push(row); size += bytes }
  }
  return parts.map(part => ({ count: part.length, text: writeIcs(part, now) }))
}

type Property = { params: string; value: string }
function endpoint({ params, value }: Property) {
  if (params === ';VALUE=DATE') return { date: dateText(value), time: null }
  const pieces = params.split(';').slice(1)
  const zones: string[] = pieces.filter(x => x === 'TZID=ASIA/SEOUL' || x === 'TZID="ASIA/SEOUL"')
  if (new Set(pieces).size !== pieces.length || zones.length > 1 || pieces.some(x => !zones.includes(x) && x !== 'VALUE=DATE-TIME')) fail(tr('지원하지 않는 시간대 또는 날짜 매개변수입니다.'))
  const m = /^(\d{8})T([01]\d|2[0-3])([0-5]\d)([0-5]\d)(Z?)$/.exec(value)
  if (!m || (m[5] === 'Z') === (zones.length === 1)) fail(tr('시간은 UTC(Z) 또는 TZID=Asia/Seoul로 명시해야 합니다.'))
  const local = `${dateText(m[1])}T${m[2]}:${m[3]}:${m[4]}`
  const ms = m[5] ? Date.parse(local + 'Z') : instant(local)
  const here = localClock(ms)
  if (here.slice(-2) !== '00' || instant(here) !== ms) fail(tr('서울 분 단위로 정확히 표현할 수 없는 시각입니다.'))
  return { date: here.slice(0, 10), time: here.slice(11, 16) }
}

function toRow(props: Map<string, Property>): IcsRow {
  for (const name of ['DTSTART', 'UID', 'SUMMARY']) if (!props.has(name)) fail(tr('{0} 항목이 없습니다.', name))
  const uid = unescapeText(props.get('UID')!.value), title = unescapeText(props.get('SUMMARY')!.value)
  if (!uid.trim() || /\s/u.test(uid) || encoder.encode(uid).length > 255) fail(tr('UID는 공백 없는 255바이트 이내여야 합니다.'))
  if (!title.trim() || [...title].length > 50) fail(tr('제목은 1~50자여야 합니다.'))
  const a = endpoint(props.get('DTSTART')!), b = props.has('DTEND') ? endpoint(props.get('DTEND')!) : null
  if (b && (a.time === null) !== (b.time === null)) fail(tr('시작과 종료의 날짜 유형이 서로 다릅니다.'))
  if (b && `${a.date} ${a.time ?? ''}` >= `${b.date} ${b.time ?? ''}`) fail(tr('종료는 시작보다 늦어야 합니다.'))
  const endDate = b ? (a.time === null ? move(b.date, -1) : b.date) : a.date
  if (a.date < '1900-01-01' || endDate > '2999-12-31' || Date.parse(endDate) - Date.parse(a.date) >= 366 * dayMs) fail(tr('일정 범위는 1900~2999년, 최대 366일입니다.'))
  if (a.time === '00:00' && b?.time === '23:59') fail(tr('00:00~23:59 시간 일정은 이 앱의 종일 일정과 구분할 수 없습니다. VALUE=DATE로 변환해 주세요.'))
  return { uid, title, date: a.date, endDate, startTime: a.time ?? '00:00', endTime: a.time === null ? '23:59' : (b?.time ?? null) }
}

export function parseIcs(source: string): IcsRow[] {
  if (encoder.encode(source).length > MAX_ICS_BYTES) fail(tr('파일은 256 KiB 이하여야 합니다.'))
  return parseCalendar(source.replace(/\r\n/g, '\n').replace(/\n[ \t]/g, ''))
}

export function parseIcsBytes(bytes: Uint8Array): IcsRow[] {
  if (bytes.length > MAX_ICS_BYTES) fail(tr('파일은 256 KiB 이하여야 합니다.'))
  const out = new Uint8Array(bytes.length)
  let n = 0
  for (let i = 0; i < bytes.length; i++) {
    const lf = bytes[i] === 13 && bytes[i + 1] === 10 ? i + 1 : i
    if (bytes[lf] === 10 && (bytes[lf + 1] === 32 || bytes[lf + 1] === 9)) { i = lf + 1; continue }
    out[n++] = bytes[i]
  }
  let text: string
  try { text = new TextDecoder('utf-8', { fatal: true }).decode(out.subarray(0, n)) }
  catch { return fail(tr('UTF-8로 저장된 .ics 파일을 선택해 주세요.')) }
  return parseCalendar(text.replace(/\r\n/g, '\n'))
}

function parseCalendar(source: string): IcsRow[] {
  const lines = source.replace(/^\uFEFF/, '').split('\n')
  if (lines.at(-1) === '') lines.pop()
  if (lines.shift()?.toUpperCase() !== 'BEGIN:VCALENDAR' || lines.pop()?.toUpperCase() !== 'END:VCALENDAR') fail(tr('단일 VCALENDAR 파일이 아닙니다.'))
  const rows: IcsRow[] = [], header = new Set<string>()
  let event: Map<string, Property> | null = null
  for (const line of lines) {
    checkText(line)
    const colon = line.indexOf(':'); if (colon < 1) fail(tr('잘못된 속성 줄입니다.'))
    const left = line.slice(0, colon).toUpperCase(), value = line.slice(colon + 1)
    const name = left.split(';', 1)[0], params = left.slice(name.length)
    if (left === 'BEGIN' && value.toUpperCase() === 'VEVENT' && !event) { event = new Map(); continue }
    if (left === 'END' && value.toUpperCase() === 'VEVENT' && event) {
      if (rows.length >= MAX_ICS_EVENTS) fail(tr('한 파일은 최대 100건입니다.'))
      rows.push(toRow(event)); event = null; continue
    }
    if (!event) {
      if (params || header.has(name) || !(name === 'VERSION' && value === '2.0' || name === 'PRODID' || name === 'CALSCALE' && value.toUpperCase() === 'GREGORIAN')) fail(tr('지원하지 않는 캘린더 속성: {0}', name === 'BEGIN' ? value.slice(0, 40) : name.slice(0, 40)))
      header.add(name); continue
    }
    if (!['DTSTAMP', 'SUMMARY', 'UID', 'DTSTART', 'DTEND', 'CLASS'].includes(name) || event.has(name)) fail(tr('지원하지 않거나 중복된 일정 속성: {0}', name === 'BEGIN' ? value.slice(0, 40) : name.slice(0, 40)))
    if (params && !['DTSTART', 'DTEND'].includes(name)) fail(tr('지원하지 않는 {0} 매개변수입니다.', name))
    if (name === 'CLASS' && !/^(PRIVATE|PUBLIC|CONFIDENTIAL)$/i.test(value)) fail(tr('지원하지 않는 CLASS입니다.'))
    event.set(name, { params, value })
  }
  if (event || !header.has('VERSION') || !rows.length) fail(tr('완전한 iCalendar 2.0 일정이 없습니다.'))
  const seen = new Map<string, string>()
  for (const row of rows) {
    const signature = JSON.stringify(row)
    if (seen.has(row.uid) && seen.get(row.uid) !== signature) fail(tr('한 파일에 내용이 다른 동일 UID 일정이 있습니다.'))
    seen.set(row.uid, signature)
  }
  return rows
}
