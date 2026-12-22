import { useEffect, useRef, useState } from 'react'
import { api, getCurrentUserId, googleConfig } from '../api'
import { loadGoogleIdentity } from '../googleIdentity'
import { tr } from '../i18n'
import { GoogleCalendarAccessError, googleRow, readGoogleMonth } from './googleCalendar'
import type { IcsRow } from './ics'

const scope = 'https://www.googleapis.com/auth/calendar.events.owned.readonly'
type Grant = { access_token?: string; error?: string }
type OAuth = {
  initTokenClient(options: {
    client_id: string; scope: string; include_granted_scopes: boolean; prompt: string
    callback: (grant: Grant) => void; error_callback: (error: { type: string }) => void
  }): { requestAccessToken(): void }
  hasGrantedAllScopes(grant: Grant, scope: string): boolean
}

export function GoogleImport({ onChanged }: { onChanged: () => void }) {
  const [month, setMonth] = useState(() => new Date(Date.now() + 32400000).toISOString().slice(0, 7))
  const [clientId, setClientId] = useState<string | null>(null)
  const [attempt, setAttempt] = useState(0)
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const [preview, setPreview] = useState<{ owner: number; rows: IcsRow[] } | null>(null)
  const [selected, setSelected] = useState<number[]>([])
  const current = useRef<AbortController | null>(null)
  useEffect(() => () => current.current?.abort(), [])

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
    if (owner === null || busy || !month || !clientId) return
    current.current?.abort()
    const action = new AbortController()
    current.current = action
    const valid = () => !action.signal.aborted && owner === getCurrentUserId()
    setBusy(true)
    setMessage('')
    setPreview(null)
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
      const events = await readGoogleMonth(month, grant.access_token, AbortSignal.any([action.signal, AbortSignal.timeout(30000)]))
      if (!valid()) return
      const rows = events.map(e => googleRow(e, tr('제목 없음'))).filter((r): r is IcsRow => r !== null)
      setPreview({ owner, rows })
      setSelected([])
      setMessage(tr('가져올 수 있는 일정 {0}건 · 제외 {1}건', rows.length, events.length - rows.length))
    } catch (error) {
      if (valid()) setMessage(error instanceof RangeError ? tr('일정이 너무 많습니다. 파일 가져오기를 이용해 주세요.')
        : error instanceof GoogleCalendarAccessError ? tr('Google 캘린더에 접근할 수 없어요. 다시 연결해 보고 문제가 계속되면 관리자에게 문의하세요.')
        : error instanceof DOMException && error.name === 'AbortError' ? tr('Google 연결이 취소됐어요.')
        : tr('Google 캘린더를 열지 못했어요. 연결 설정과 팝업 허용 여부를 확인하세요.'))
    } finally { if (valid()) setBusy(false) }
  }

  async function save() {
    if (!preview || busy || preview.owner !== getCurrentUserId() || !selected.length || selected.length > 100) return
    setBusy(true)
    const result = await api<{ created: number; skipped: number }>('POST', '/api/calendar/ical', selected.map(i => preview.rows[i]))
    setBusy(false)
    if (preview.owner !== getCurrentUserId()) return
    if (!result.ok || !result.data) { setMessage(result.message); return }
    setMessage(tr('새 일정 {0}건 저장, 기존 UID {1}건 건너뜀. 기존 내용은 바꾸지 않았습니다.', result.data.created, result.data.skipped))
    setPreview(null)
    if (result.data.created) onChanged()
  }

  return <div className="tools-panel"><fieldset className="tools-card" disabled={busy}>
    <legend>{tr('Google 캘린더 가져오기')}</legend>
    <p className="tools-hint">{tr('기본 캘린더를 읽어 선택한 일정을 나만 보기로 복사합니다. 서울 시간 기준이며 Google 원본은 바뀌지 않습니다.')}</p>
    <label>{tr('가져올 월')} <input type="month" value={month} onChange={e => {
      setMonth(e.target.value); setPreview(null); setMessage('')
    }} /></label>
    <div className="tools-actions">
      <button type="button" className="tools-secondary" disabled={!month || clientId === null} onClick={() => {
        if (clientId) void start()
        else { setClientId(null); setAttempt(n => n + 1) }
      }}>
        {clientId === null ? tr('Google 연결 준비') : clientId ? tr('Google 캘린더 연결 및 미리보기') : tr('Google 연결 다시 시도')}
      </button>
    </div>
    <p aria-live="polite" className="tools-hint">{clientId === '' ? tr('Google 연결 설정과 네트워크를 확인해 주세요.') : busy ? tr('처리 중…') : message}</p>
    {preview && preview.owner === getCurrentUserId() && preview.rows.length > 0 && <>
      <p className="tools-hint">{tr('한 번에 100건까지 선택하세요. 같은 UID는 건너뛰며 반복 일정은 회차별로 저장합니다.')}</p>
      <label className="flex min-h-11 items-center gap-2 text-sm">
        <input type="checkbox" checked={preview.rows.slice(0, 100).every((_, i) => selected.includes(i))}
          onChange={e => setSelected(e.target.checked ? preview.rows.slice(0, 100).map((_, i) => i) : [])} />
        {tr('앞에서 {0}건 선택', Math.min(preview.rows.length, 100))}
      </label>
      <div className="max-h-56 overflow-y-auto">
        {preview.rows.map((row, i) => <label key={i} className="flex min-h-11 items-center gap-2 text-sm">
          <input type="checkbox" checked={selected.includes(i)} disabled={!selected.includes(i) && selected.length >= 100}
            onChange={e => setSelected(e.target.checked ? [...selected, i] : selected.filter(n => n !== i))} />
          <span className="break-all">{row.date} {row.allDay ? tr('종일') : row.startTime}
            {row.endDate !== row.date && ' – ' + row.endDate}{!row.allDay && ' – ' + row.endTime} · {row.title}</span>
        </label>)}
      </div>
      <div className="tools-actions">
        <button type="button" className="tools-primary" disabled={!selected.length} onClick={() => void save()}>{tr('선택한 일정 {0}건 가져오기', selected.length)}</button>
        <button type="button" className="tools-secondary" onClick={() => { setPreview(null); setMessage('') }}>{tr('취소')}</button>
      </div>
    </>}
  </fieldset></div>
}
