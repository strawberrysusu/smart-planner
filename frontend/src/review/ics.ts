// 이 파일 한눈에 보기: ics.ts
// [한마디로]
// 브라우저 안에서 우리 일정 목록과 .ics 파일의 글자를 서로 바꿔요. 화면을 그리거나 서버로 보내는 일은 IcsPanel.tsx 가 해요.
// 현재 달력의 "일정 도구 → 일정 파일"에서 쓰고, 파일에 적힌 인터넷 주소를 찾아가지는 않아요.
//
// [읽을 순서]
// 내보내기는 writeIcs → 시각과 글자 변환 → 긴 줄 접기 순서예요.
// 가져오기는 parseIcsBytes → parseCalendar → toRow → endpoint 순서로 읽어 보세요.
// 예를 들어 "12월 1일 하루 종일"은 파일에 시작일 12월 1일, 종료 경계 12월 2일로 써요.
// 종료 경계가 되면 끝났다는 뜻이라, 가져올 때는 하루를 빼서 마지막으로 차지한 날짜를 구해요.
//
// [낱말 풀이]
// - 바이트는 파일 크기를 재는 단위예요. UTF-8 은 글자를 바이트에 담는 방법이고 한글 한 음절은 보통 3바이트예요.
// - UTC 는 세계 시각을 맞추는 기준이에요. 시각 끝의 Z 는 UTC, TZID=Asia/Seoul 은 서울 시계로 읽으라는 표시예요.
// - UID 는 일정의 고유 이름, SUMMARY 는 제목, DTSTART 는 시작, DTEND 는 종료예요.
// - 이 앱에서 이해할 수 있는 항목만 받아요. 지원하지 않는 내용을 조용히 빼고 저장하면 입력한 정보가 사라질 수 있어요.

import { isAllDaySchedule } from '../allDay.ts'
// Local, deliberately narrow iCalendar 2.0 profile. Nothing in the file is a URL to fetch.
// export 는 다른 파일에서도 쓸 수 있게 해요. 가져오기 한도는 256 KiB(262,144바이트)와 일정 100건이에요.
import { tr } from '../i18n.ts'

export const MAX_ICS_BYTES = 256 * 1024
export const MAX_ICS_EVENTS = 100
export type IcsRow = { allDay?: boolean; uid: string; title: string; date: string; endDate: string | null; startTime: string; endTime: string | null }
// encoder 로 글자의 실제 바이트 수를 세요. dayMs 는 24시간을 밀리초로 쓴 값이에요.
const encoder = new TextEncoder()
const dayMs = 86_400_000
// 컴퓨터의 지역 설정과 관계없이 서울 기준 00~23시로 읽도록 미리 준비해요.
const seoul = new Intl.DateTimeFormat('en-GB', { timeZone: 'Asia/Seoul', hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit' })
// fail 은 잘못된 내용을 찾는 즉시 멈추고 설명을 올려 보내요. never 는 정상 결과로 돌아오지 않는다는 뜻이에요.
function fail(message: string): never { throw new Error(message) }

// localClock 은 하나의 시점을 서울 달력과 시계의 "2026-12-01T09:30:00" 같은 글자로 바꿔요.
function localClock(ms: number) {
  // formatToParts 가 연·월·일 같은 부분을 나눠 주면 키와 값으로 묶어 p.year 처럼 읽어요.
  const p = Object.fromEntries(seoul.formatToParts(ms).map(({ type, value }) => [type, value]))
  return `${p.year}-${p.month}-${p.day}T${p.hour}:${p.minute}:${p.second}`
}

// instant 는 반대로 서울에서 본 글자가 실제 어느 순간을 가리키는지 찾아요.
function instant(local: string) {
  // 먼저 비교 기준으로 같은 숫자를 UTC 로 읽어요. 아직 이 값이 정답은 아니에요.
  const naive = Date.parse(local + 'Z')
  // Sample both sides of a possible historical Seoul clock transition. Reject gaps and overlaps.
  // 전날·당일·다음 날에 서울 시계와 UTC 의 차이를 구해요. 과거 시계가 바뀐 날에는 차이가 둘일 수도 있어요.
  // Set 은 같은 값을 한 번만 담아요. 가능한 차이만큼 빼고 서울 시각으로 되돌려 원래 글자와 같은지 검사해요.
  const offsets = new Set([-dayMs, 0, dayMs].map(d => Date.parse(localClock(naive + d) + 'Z') - (naive + d)))
  const matches = [...offsets].map(o => naive - o).filter(ms => localClock(ms) === local)
  // 일치하는 순간이 없거나 두 개라면 하나를 임의로 고르지 않고 사용자에게 알려요.
  if (matches.length !== 1) fail(tr('서울의 과거 시계 변경으로 모호하거나 존재하지 않는 시각입니다.'))
  return matches[0]
}

// dateText 는 여덟 자리 "20261201"을 "2026-12-01"로 바꿔요. /와 / 사이의 규칙을 정규식이라고 해요.
function dateText(compact: string) {
  if (!/^\d{8}$/.test(compact)) fail(tr('날짜 형식이 올바르지 않습니다.'))
  // slice 는 시작 위치를 포함하고 끝 위치 직전까지 잘라요. 예를 들어 0~4 직전은 연도 네 자리예요.
  const iso = `${compact.slice(0, 4)}-${compact.slice(4, 6)}-${compact.slice(6)}`
  const ms = Date.parse(iso + 'T00:00:00Z')
  // 일부 잘못된 날짜는 자바스크립트가 다음 달로 넘길 수 있어요. 다시 글자로 바꿔 원본과 같은지 확인해요.
  if (!Number.isFinite(ms) || new Date(ms).toISOString().slice(0, 10) !== iso) fail(tr('존재하지 않는 날짜입니다.'))
  return iso
}

// move 는 UTC 자정에 정해진 날 수를 더해요. -1을 넣으면 전날이 돼요.
function move(date: string, days: number) { return new Date(Date.parse(date + 'T00:00:00Z') + days * dayMs).toISOString().slice(0, 10) }
// stamp 는 UTC 시각에서 붙임표와 콜론, 밀리초를 빼 20261201T003000Z 처럼 적어요.
function stamp(ms: number) { return new Date(ms).toISOString().replace(/[-:]/g, '').replace(/\.\d{3}Z$/, 'Z') }
// checkText 는 지원하지 않는 제어 문자나 깨진 문자 조각을 거절해요.
function checkText(s: string) {
  // eslint-disable-next-line no-control-regex
  if (/[\u0000-\u0008\u000b-\u001f\u007f-\u009f]/u.test(s) || /[\uD800-\uDFFF]/u.test(s)) fail(tr('텍스트에 지원하지 않는 제어 문자가 있습니다.'))
}

// escapeIcsText 는 일반 글자가 파일의 구분 기호로 오해되지 않도록 바꿔요.
// 예를 들어 제목 "빵, 우유"의 쉼표 앞에 역슬래시를 붙여요. 서로 다른 줄바꿈 방식도 하나로 맞춰요.
export function escapeIcsText(s: string) {
  const value = s.replace(/\r\n?/g, '\n'); checkText(value)
  return value.replace(/\\/g, '\\\\').replace(/\n/g, '\\n').replace(/[,;]/g, '\\$&')
}

// unescapeText 는 반대로 복원해요. 역슬래시가 없으면 그대로 붙이고, 있으면 바로 다음 글자까지 한 쌍으로 봐요.
function unescapeText(s: string) {
  let out = ''
  for (let i = 0; i < s.length; i++) {
    if (s[i] !== '\\') { out += s[i]; continue }

    // +i 는 먼저 한 칸 이동한 다음 읽어요. n 이면 줄바꿈으로, 쉼표·세미콜론·역슬래시면 그 글자로 돌려요.
    const c = s[++i]
    if (c === 'n' || c === 'N') out += '\n'
    else if (c === ',' || c === ';' || c === '\\') out += c
    else fail(tr('지원하지 않는 텍스트 이스케이프입니다.'))
  }
  checkText(out); return out
}

// foldIcsLine 은 파일 한 줄을 75바이트 안에서 접어요. 글자 수와 바이트 수가 다를 수 있어 하나씩 재요.
export function foldIcsLine(line: string) {
  let out = '', bytes = 0
  for (const ch of line) {
    const size = encoder.encode(ch).length
    // 다음 글자가 한도를 넘기면 줄을 바꾸고 공백 하나를 넣어요. 그 공백도 1바이트로 세요.
    if (bytes + size > 75) { out += '\r\n '; bytes = 1 }
    out += ch; bytes += size
  }
  return out
}

// writeIcs 는 전체 일정 목록을 받아 한 파일의 글자를 만들어요. now 를 따로 안 주면 지금 시각을 써요.
export function writeIcs(rows: IcsRow[], now = Date.now()) {
  // VCALENDAR 는 파일을 감싸는 틀, VEVENT 는 그 안의 일정 한 건이에요.
  const lines = ['BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//Smart Planner//Local calendar//KO', 'CALSCALE:GREGORIAN']
  for (const r of rows) {
    // 일정마다 이름, 내보낼 때의 시각, 제목, 공개 등급을 적어요. PRIVATE 라고 적어도 파일에는 제목이 그대로 보여요.
    lines.push('BEGIN:VEVENT', `UID:${escapeIcsText(r.uid)}`, `DTSTAMP:${stamp(now)}`, `SUMMARY:${escapeIcsText(r.title)}`, 'CLASS:PRIVATE')
    const end = r.endDate ?? r.date
    if (isAllDaySchedule(r)) {
      lines.push('DTSTART;VALUE=DATE:' + r.date.replaceAll('-', ''), 'DTEND;VALUE=DATE:' + move(end, 1).replaceAll('-', ''))
    } else {
      // 시각이 있는 일정은 서울 기준을 실제 시점으로 바꿔 UTC 로 적어요.
      lines.push('DTSTART:' + stamp(instant(r.date + 'T' + r.startTime + ':00')))
      if (r.endTime) {
        // 끝 날짜 없이 22시부터 02시까지라면 끝은 다음 날이에요. 종료 시각을 모르면 종료 줄을 생략해요.
        const last = !r.endDate && r.endTime < r.startTime ? move(r.date, 1) : end
        lines.push('DTEND:' + stamp(instant(last + 'T' + r.endTime + ':00')))
      }
    }
    lines.push('END:VEVENT')
  }
  // 달력을 닫고 긴 줄을 접어 연결해요. 줄 끝은 파일 규칙에 맞춰 두 문자로 적어요.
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

// 한 줄에서 "언제인지"에 해당하는 값(value)과 그 값을 읽을 조건(params)을 분리해 둬요.
type Property = { params: string; value: string }
// endpoint 는 시작이나 종료를 날짜와 시각으로 나눠요. 종일이면 시각 칸이 비어요.
function endpoint({ params, value }: Property) {
  if (params === ';VALUE=DATE') return { date: dateText(value), time: null }
  // Only the two supported timezone representations. A floating date-time is not Seoul implicitly.
  // 세미콜론 뒤의 조건들을 읽어 지원하는 시간대만 남겨요. 조건이 중복되거나 모르는 설정이 있으면 멈춰요.
  const pieces = params.split(';').slice(1)
  const zones: string[] = pieces.filter(x => x === 'TZID=ASIA/SEOUL' || x === 'TZID="ASIA/SEOUL"')
  if (new Set(pieces).size !== pieces.length || zones.length > 1 || pieces.some(x => !zones.includes(x) && x !== 'VALUE=DATE-TIME')) fail(tr('지원하지 않는 시간대 또는 날짜 매개변수입니다.'))
  // 여덟 자리 날짜와 시·분·초를 읽어요. 끝의 Z 와 서울 표시가 둘 다 있거나 둘 다 없으면 모호해서 거절해요.
  const m = /^(\d{8})T([01]\d|2[0-3])([0-5]\d)([0-5]\d)(Z?)$/.exec(value)
  if (!m || (m[5] === 'Z') === (zones.length === 1)) fail(tr('시간은 UTC(Z) 또는 TZID=Asia/Seoul로 명시해야 합니다.'))
  const local = `${dateText(m[1])}T${m[2]}:${m[3]}:${m[4]}`
  // UTC 로 적힌 값과 서울 값 모두 실제 순간으로 바꾼 뒤 서울 시각으로 다시 읽어요.
  const ms = m[5] ? Date.parse(local + 'Z') : instant(local)
  const here = localClock(ms)
  // 앱에서 초 단위는 담지 못하므로 분까지만으로 정확히 되살릴 수 있어야 해요.
  if (here.slice(-2) !== '00' || instant(here) !== ms) fail(tr('서울 분 단위로 정확히 표현할 수 없는 시각입니다.'))
  return { date: here.slice(0, 10), time: here.slice(11, 16) }
}

// toRow 는 한 일정의 항목들을 화면에서 쓰는 IcsRow 로 바꿔요. Map 은 이름으로 값을 찾는 표예요.
function toRow(props: Map<string, Property>): IcsRow {
  for (const name of ['DTSTART', 'UID', 'SUMMARY']) if (!props.has(name)) fail(tr('{0} 항목이 없습니다.', name))
  // 필수 항목이 있는지 확인해서 get 뒤에 ! 를 붙여요. 여기서는 값이 있다고 TypeScript 에 알려 주는 뜻이에요.
  const uid = unescapeText(props.get('UID')!.value), title = unescapeText(props.get('SUMMARY')!.value)
  if (!uid.trim() || /\s/u.test(uid) || encoder.encode(uid).length > 255) fail(tr('UID는 공백 없는 255바이트 이내여야 합니다.'))
  if (!title.trim() || [...title].length > 50) fail(tr('제목은 1~50자여야 합니다.'))
  // 시작과 끝은 둘 다 종일이거나 둘 다 시각을 포함해야 해요. 종료가 시작과 같거나 더 빠르면 거절해요.
  const a = endpoint(props.get('DTSTART')!), b = props.has('DTEND') ? endpoint(props.get('DTEND')!) : null
  if (b && (a.time === null) !== (b.time === null)) fail(tr('시작과 종료의 날짜 유형이 서로 다릅니다.'))
  if (b && `${a.date} ${a.time ?? ''}` >= `${b.date} ${b.time ?? ''}`) fail(tr('종료는 시작보다 늦어야 합니다.'))
  // 종일이면 파일의 끝 경계에서 하루를 빼요. 첫날도 포함해 최대 366일이에요.
  const endDate = b ? (a.time === null ? move(b.date, -1) : b.date) : a.date
  if (a.date < '1900-01-01' || endDate > '2999-12-31' || Date.parse(endDate) - Date.parse(a.date) >= 366 * dayMs) fail(tr('일정 범위는 1900~2999년, 최대 366일입니다.'))
  return { uid, title, allDay: a.time === null, date: a.date, endDate, startTime: a.time ?? '00:00', endTime: a.time === null ? '23:59' : (b?.time ?? null) }
}

// parseIcs 는 이미 글자로 읽은 내용을 받아요. 다음 줄이 공백이나 탭으로 시작하면 앞줄과 이어요.
export function parseIcs(source: string): IcsRow[] {
  if (encoder.encode(source).length > MAX_ICS_BYTES) fail(tr('파일은 256 KiB 이하여야 합니다.'))
  return parseCalendar(source.replace(/\r\n/g, '\n').replace(/\n[ \t]/g, ''))
}

// 실제 파일을 고를 때는 parseIcsBytes 로 들어와요. 한글 한 글자의 바이트 중간에 줄이 접혔을 수도 있어서
// 먼저 바이트 단계에서 줄을 이은 뒤 UTF-8 글자로 읽어야 글자가 깨지지 않아요.
// Unfold octets BEFORE strict UTF-8 decoding: some exporters fold within a multibyte character.
export function parseIcsBytes(bytes: Uint8Array): IcsRow[] {
  if (bytes.length > MAX_ICS_BYTES) fail(tr('파일은 256 KiB 이하여야 합니다.'))
  const out = new Uint8Array(bytes.length)
  let n = 0
  // 13·10은 줄 끝을 표시하는 숫자예요. 뒤에 공백(32)이나 탭(9)이 있으면 접힌 표시만 건너뛰어요.
  for (let i = 0; i < bytes.length; i++) {
    const lf = bytes[i] === 13 && bytes[i + 1] === 10 ? i + 1 : i
    if (bytes[lf] === 10 && (bytes[lf + 1] === 32 || bytes[lf + 1] === 9)) { i = lf + 1; continue }
    out[n++] = bytes[i]
  }
  let text: string
  // fatal 이 켜져 있어 깨진 글자를 임의의 물음표로 대체하지 않고 오류로 알려요.
  try { text = new TextDecoder('utf-8', { fatal: true }).decode(out.subarray(0, n)) }
  catch { return fail(tr('UTF-8로 저장된 .ics 파일을 선택해 주세요.')) }
  return parseCalendar(text.replace(/\r\n/g, '\n'))
}

// parseCalendar 는 글자를 줄 단위로 읽어 일정 목록을 만들어요. 첫머리의 인코딩 표시와 마지막 빈 줄을 정리해요.
function parseCalendar(source: string): IcsRow[] {
  const lines = source.replace(/^\uFEFF/, '').split('\n')
  if (lines.at(-1) === '') lines.pop()
  // 달력 전체를 열고 닫는 표시를 확인해요. header 는 공통 설정, event 는 지금 읽고 있는 한 건이에요.
  if (lines.shift()?.toUpperCase() !== 'BEGIN:VCALENDAR' || lines.pop()?.toUpperCase() !== 'END:VCALENDAR') fail(tr('단일 VCALENDAR 파일이 아닙니다.'))
  const rows: IcsRow[] = [], header = new Set<string>()
  let event: Map<string, Property> | null = null
  for (const line of lines) {
    checkText(line)
    // 첫 콜론까지만 나눠요. "SUMMARY:공부: 자바"라면 제목 안쪽 콜론은 남아요.
    const colon = line.indexOf(':'); if (colon < 1) fail(tr('잘못된 속성 줄입니다.'))
    const left = line.slice(0, colon).toUpperCase(), value = line.slice(colon + 1)
    const name = left.split(';', 1)[0], params = left.slice(name.length)
    // VEVENT 가 열리면 새 표에 모으고 닫히면 100건 이내인지 확인한 뒤 toRow 로 변환해요.
    if (left === 'BEGIN' && value.toUpperCase() === 'VEVENT' && !event) { event = new Map(); continue }
    if (left === 'END' && value.toUpperCase() === 'VEVENT' && event) {
      if (rows.length >= MAX_ICS_EVENTS) fail(tr('한 파일은 최대 100건입니다.'))
      rows.push(toRow(event)); event = null; continue
    }
    // 일정 바깥에서는 버전·작성 도구·달력 종류처럼 이해하는 공통 설정만 받아요.
    if (!event) {
      if (params || header.has(name) || !(name === 'VERSION' && value === '2.0' || name === 'PRODID' || name === 'CALSCALE' && value.toUpperCase() === 'GREGORIAN')) fail(tr('지원하지 않는 캘린더 속성: {0}', name === 'BEGIN' ? value.slice(0, 40) : name.slice(0, 40)))
      header.add(name); continue
    }
    // 일정 안에서도 읽을 수 없는 항목이나 같은 이름이 두 번 들어온 경우를 거절해요.
    if (!['DTSTAMP', 'SUMMARY', 'UID', 'DTSTART', 'DTEND', 'CLASS'].includes(name) || event.has(name)) fail(tr('지원하지 않거나 중복된 일정 속성: {0}', name === 'BEGIN' ? value.slice(0, 40) : name.slice(0, 40)))
    if (params && !['DTSTART', 'DTEND'].includes(name)) fail(tr('지원하지 않는 {0} 매개변수입니다.', name))
    if (name === 'CLASS' && !/^(PRIVATE|PUBLIC|CONFIDENTIAL)$/i.test(value)) fail(tr('지원하지 않는 CLASS입니다.'))
    event.set(name, { params, value })
  }
  // 닫지 않은 일정이 있거나 버전이나 실제 일정이 하나도 없으면 완성된 자료가 아니에요.
  if (event || !header.has('VERSION') || !rows.length) fail(tr('완전한 iCalendar 2.0 일정이 없습니다.'))
  // 마지막으로 UID 마다 변환한 내용을 비교해요. 같은 UID 에 내용이 다르면 어느 것이 맞는지 몰라 전체를 거절해요.
  // 내용까지 같은 중복은 그대로 돌려주고, 서버에서 새로 저장한 수와 건너뛴 수를 나눠 알려 줘요.
  const seen = new Map<string, string>()
  for (const row of rows) {
    const signature = JSON.stringify(row)
    if (seen.has(row.uid) && seen.get(row.uid) !== signature) fail(tr('한 파일에 내용이 다른 동일 UID 일정이 있습니다.'))
    seen.set(row.uid, signature)
  }
  return rows
}
