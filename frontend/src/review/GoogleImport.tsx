import { useEffect, useRef, useState } from 'react'
import { api, getCurrentUserId, googleConfig } from '../api'
import { todayKey } from '../dates'
import { loadGoogleIdentity } from '../googleIdentity'
import { tr } from '../i18n'
import { GoogleCalendarAccessError, googleRow, readGoogleMonth, validGoogleRange, type GoogleRow } from './googleCalendar'
import { googleImportBatches } from './googleImportBatches'
import { swatches } from '../labelColors'
import { remindText } from '../reminders'

const scope = 'https://www.googleapis.com/auth/calendar.events.owned.readonly'
type Grant = { access_token?: string; error?: string }
type OAuth = {
  initTokenClient(options: {
    client_id: string; scope: string; include_granted_scopes: boolean; prompt: string
    callback: (grant: Grant) => void; error_callback: (error: { type: string }) => void
  }): { requestAccessToken(): void }
  hasGrantedAllScopes(grant: Grant, scope: string): boolean
}

type Preview = { owner: number; rows: GoogleRow[] }
type Counts = { created: number; skipped: number }

function PreviewRow({ row, checked, toggle }: { row: GoogleRow; checked: boolean; toggle: () => void }) {
  return <div className="border-b border-[var(--tools-outline)] last:border-0">
    <label className="flex items-center gap-3 cursor-pointer px-3 py-2 min-h-11">
      <input type="checkbox" checked={checked} onChange={toggle} />
      {row.eventColor && <span className="size-2 shrink-0 rounded-full" style={{ backgroundColor: swatches[row.eventColor] }} />}
      <span className="min-w-0">
        <span className="block font-medium">{row.title}</span>
        <span className="tools-hint tabular-nums">
          {row.date} {row.allDay ? tr('종일') : row.startTime}
          {row.endDate !== row.date && ' – ' + row.endDate}{!row.allDay && ' – ' + row.endTime}
          {row.remindMinutes && ' · ' + remindText(row.remindMinutes)}
        </span>
      </span>
    </label>
    {(row.address || row.memo || row.meetingUrl) && <details className="tools-hint ml-10 mr-3 mb-2">
      <summary className="cursor-pointer">{tr('일정 상세 정보')}</summary>
      {row.address && <p>{row.address}</p>}
      {row.meetingUrl && <p>{row.meetingUrl}</p>}
      {row.memo && <p className="whitespace-pre-wrap">{row.memo}</p>}
    </details>}
  </div>
}

export function GoogleImport({ onChanged }: { onChanged: () => void }) {
  const [today] = useState(() => todayKey().slice(0, 7))
  const [month, setMonth] = useState(today)
  const [endMonth, setEndMonth] = useState(today)
  const [clientId, setClientId] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const [preview, setPreview] = useState<Preview | null>(null)
  const [selected, setSelected] = useState(new Set<GoogleRow>())
  const [reminders, setReminders] = useState(false)
  const current = useRef<AbortController | null>(null)
  useEffect(() => () => current.current?.abort(), [])
  const rows = preview?.owner === getCurrentUserId() ? preview.rows : []
  const validRange = validGoogleRange(month, endMonth)

  function reset() {
    setPreview(null)
    setSelected(new Set())
    setReminders(false)
    setMessage('')
  }

  function range(start: string, end: string) {
    reset()
    setMonth(start)
    setEndMonth(end)
  }

  // 팝업은 사용자 클릭과 같은 실행 흐름에서 열어야 하므로 SDK를 미리 준비한다.
  useEffect(() => {
    let active = true
    async function prepare() {
      try {
        const config = await googleConfig()
        if (!active) return
        if (!config.ok || !config.data?.enabled || !config.data.clientId) throw Error()
        await loadGoogleIdentity()
        if (active) setClientId(config.data.clientId)
      } catch {
        if (active) setClientId('')
      }
    }
    void prepare()
    return () => { active = false }
  }, [attempt])

  async function start() {
    const owner = getCurrentUserId()
    if (owner === null || busy || !validRange || !clientId) return
    current.current?.abort()
    const action = new AbortController()
    current.current = action
    const valid = () => !action.signal.aborted && owner === getCurrentUserId()
    reset()
    setBusy(true)
    setMessage(tr('처리 중…'))
    try {
      const sdk = (window as Window & { google?: { accounts?: { oauth2?: OAuth } } }).google?.accounts?.oauth2
      if (!sdk) throw Error()
      const grant = await new Promise<Grant>((resolve, reject) => {
        const cancel = () => reject(new DOMException('', 'AbortError'))
        action.signal.addEventListener('abort', cancel, { once: true })
        sdk.initTokenClient({ client_id: clientId, scope, include_granted_scopes: false, prompt: 'select_account consent',
          callback: resolve, error_callback: error => error.type === 'popup_closed' ? cancel() : reject(new Error()) }).requestAccessToken()
      })
      if (!valid()) return
      if (grant.error || !grant.access_token || !sdk.hasGrantedAllScopes(grant, scope)) {
        setMessage(tr('Google 캘린더 읽기 권한이 필요합니다.'))
        return
      }
      const events = await readGoogleMonth(month, grant.access_token,
        AbortSignal.any([action.signal, AbortSignal.timeout(30000)]), endMonth)
      if (!valid()) return
      const unique = new Map<string, GoogleRow>()
      for (const event of events) {
        const row = googleRow(event, tr('제목 없음'))
        if (row) unique.set(row.uid, row)
      }
      setPreview({ owner, rows: [...unique.values()] })
      setMessage(tr('가져올 수 있는 일정 {0}건 · 제외 {1}건', unique.size, events.length - unique.size))
    } catch (error) {
      if (valid()) setMessage(error instanceof RangeError ? tr('한 번에 500건까지 가져올 수 있어요. 기간을 줄여 주세요.')
        : error instanceof GoogleCalendarAccessError ? tr('Google 캘린더에 접근할 수 없어요. 다시 연결해 보고 문제가 계속되면 관리자에게 문의하세요.')
        : error instanceof DOMException && error.name === 'AbortError' ? tr('Google 연결이 취소됐어요.')
        : tr('Google 캘린더를 열지 못했어요. 연결 설정과 팝업 허용 여부를 확인하세요.'))
    } finally { if (valid()) setBusy(false) }
  }

  async function save() {
    if (!preview || busy || preview.owner !== getCurrentUserId() || !selected.size) return
    const pending = rows.filter(row => selected.has(row))
    const action = new AbortController()
    current.current = action
    const valid = () => !action.signal.aborted && preview.owner === getCurrentUserId()
    setBusy(true)
    let created = 0
    let skipped = 0
    try {
      for (const batch of googleImportBatches(pending, reminders)) {
        if (!valid()) return
        setMessage(tr('{0}건 중 {1}건 처리했어요. 창을 닫으면 다음 묶음부터 중단돼요.', pending.length, created + skipped))
        let result = await api<Counts>('POST', '/api/calendar/ical', batch)
        if (valid() && result.status === 429 && created + skipped > 0) {
          setMessage(tr('한 번에 보낼 수 있는 양을 넘어서 1분 뒤에 이어서 가져와요. 창을 닫으면 중단돼요.'))
          const pause = AbortSignal.any([action.signal, AbortSignal.timeout(61000)])
          await new Promise<void>(resolve => pause.addEventListener('abort', () => resolve(), { once: true }))
          if (!valid()) return
          result = await api<Counts>('POST', '/api/calendar/ical', batch)
        }
        if (preview.owner !== getCurrentUserId()) return
        const counts = result.data
        if (!result.ok || !counts || !Number.isInteger(counts.created) || !Number.isInteger(counts.skipped)
          || counts.created < 0 || counts.skipped < 0 || counts.created + counts.skipped !== batch.length) {
          if (!valid()) return
          const done = new Set(pending.slice(0, created + skipped))
          setPreview({ owner: preview.owner, rows: rows.filter(row => !done.has(row)) })
          setSelected(new Set(pending.slice(done.size)))
          setMessage(tr('저장 확인 {0}건 · 중복 {1}건. 남은 선택 항목은 다시 시도할 수 있어요.', created, skipped)
            + ' ' + (result.message || tr('저장 결과를 확인하지 못했어요.')))
          return
        }
        created += counts.created
        skipped += counts.skipped
      }
      if (valid()) {
        reset()
        setMessage(tr('새 일정 {0}건 저장 · 중복 {1}건 건너뜀. 기존 일정은 그대로예요.', created, skipped))
      }
    } finally {
      if (valid()) setBusy(false)
      if (created && preview.owner === getCurrentUserId()) onChanged()
    }
  }

  return <div className="tools-panel"><fieldset className="tools-card" disabled={busy}>
    <legend>{tr('Google 캘린더 가져오기')}</legend>
    <p className="tools-hint">{tr('기본 캘린더를 읽어 선택한 일정을 나만 보기로 복사합니다. 서울 시간 기준이며 Google 원본은 바뀌지 않습니다.')}</p>
    <div className="tools-row">
      <label>{tr('시작 월')}<input type="month" min="1900-01" max="2999-12" value={month}
        onChange={e => range(e.target.value, e.target.value > endMonth ? e.target.value : endMonth)} /></label>
      <label>{tr('종료 월')}<input type="month" min={month || '1900-01'} max="2999-12" value={endMonth}
        onChange={e => range(month, e.target.value)} /></label>
    </div>
    <div className="tools-actions">
      <button type="button" className="tools-link" onClick={() => range(today, today)}>{tr('이번 달')}</button>
      <button type="button" className="tools-link" onClick={() => range(today.slice(0, 4) + '-01', today.slice(0, 4) + '-12')}>{tr('올해 전체')}</button>
      <span className="tools-hint">{tr('최대 12개월 · 500건')}</span>
    </div>
    {!validRange && <p role="alert">{tr('시작 월부터 종료 월까지 12개월 이내로 선택해 주세요.')}</p>}
    <p className="tools-hint">{tr('메모·장소·회의 링크도 옮겨요. 색상은 비슷한 색으로 맞추고 반복 일정은 날짜별로 저장해요.')}</p>
    <div className="tools-actions">
      <button type="button" className={rows.length ? 'tools-secondary' : 'tools-primary'} disabled={!validRange || clientId === null} onClick={() => {
        if (clientId) void start()
        else if (clientId === '') { setClientId(null); setAttempt(n => n + 1) }
      }}>
        {clientId === null ? tr('Google 연결 준비') : clientId ? tr('Google 캘린더 연결 및 미리보기') : tr('Google 연결 다시 시도')}
      </button>
    </div>
    <p aria-live="polite" className={clientId === '' || message ? 'tools-summary' : 'hidden'}>
      {clientId === '' ? tr('Google 연결 설정과 네트워크를 확인해 주세요.') : message}
    </p>
    {rows.length > 0 && <>
      <div className="tools-actions justify-between">
        <label className="flex items-center gap-2 min-h-10 cursor-pointer">
          <input type="checkbox" checked={selected.size === rows.length}
            ref={el => { if (el) el.indeterminate = selected.size > 0 && selected.size < rows.length }}
            onChange={e => setSelected(new Set(e.target.checked ? rows : []))} />
          {tr('전체 선택')}
        </label>
        <span className="tools-hint">{tr('{0}건 중 {1}건 선택', rows.length, selected.size)}</span>
      </div>
      <div className="max-h-64 overflow-y-auto overscroll-contain rounded-xl border border-[var(--tools-outline)] bg-[var(--tools-bg)]">
        {rows.map(row => <PreviewRow key={row.uid} row={row} checked={selected.has(row)} toggle={() => {
          const next = new Set(selected)
          if (next.has(row)) next.delete(row)
          else next.add(row)
          setSelected(next)
        }} />)}
      </div>
      {rows.some(row => row.remindMinutes != null) && <label className="flex items-center gap-2 min-h-10 cursor-pointer">
        <input type="checkbox" checked={reminders} onChange={e => setReminders(e.target.checked)} />
        {tr('일정별 알림 가져오기 (지원하는 팝업 알림 중 아직 지나지 않은 1개)')}
      </label>}
      <div className="tools-actions">
        <button type="button" className="tools-primary" disabled={!selected.size} onClick={() => void save()}>{tr('선택한 일정 {0}건 가져오기', selected.size)}</button>
        <button type="button" className="tools-secondary" onClick={reset}>{tr('취소')}</button>
      </div>
    </>}
  </fieldset></div>
}
