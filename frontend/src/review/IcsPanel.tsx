import { useRef, useState } from 'react'
import { api, getCurrentUserId } from '../api'
import { MAX_ICS_BYTES, MAX_ICS_EVENTS, parseIcsBytes, writeIcs } from './ics'
import type { IcsRow } from './ics'
import { tr } from '../i18n'

type Props = { scheduleId: number | null; onChanged: () => void }
type Preview = { rows: IcsRow[]; owner: number; name: string }
export function IcsPanel({ scheduleId, onChanged }: Props) {
  const [preview, setPreview] = useState<Preview | null>(null)
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const lock = useRef(false)
  async function run(action: () => Promise<void>) {
    if (lock.current) return
    lock.current = true; setBusy(true); setMessage('')
    try { await action() }
    catch (e) { setMessage(e instanceof Error ? e.message : tr('파일을 처리하지 못했습니다.')) }
    finally { lock.current = false; setBusy(false) }
  }

  async function selectFile(file?: File) {
    setPreview(null)
    if (!file) return
    const owner = getCurrentUserId()
    if (owner === null) throw new Error(tr('로그인한 내 캘린더에서만 사용할 수 있습니다.'))
    if (file.size > MAX_ICS_BYTES) throw new Error(tr('파일은 256 KiB 이하여야 합니다.'))
    const rows = parseIcsBytes(new Uint8Array(await file.arrayBuffer()))
    if (getCurrentUserId() !== owner) throw new Error(tr('계정이 바뀌었습니다. 파일을 다시 선택해 주세요.'))
    setPreview({ rows, name: file.name, owner })
  }

  async function save() {
    if (!preview || getCurrentUserId() !== preview.owner) { setPreview(null); throw new Error(tr('파일을 다시 선택해 주세요.')) }
    const result = await api<{ created: number; skipped: number }>('POST', '/api/calendar/ical', preview.rows)
    if (!result.ok || !result.data) throw new Error(result.message || tr('저장 결과를 확인하지 못했습니다. 같은 파일로 다시 시도할 수 있습니다.'))
    setMessage(tr('새 일정 {0}건 저장, 기존 UID {1}건 건너뜀. 기존 내용은 바꾸지 않았습니다.', result.data.created, result.data.skipped))
    setPreview(null); if (result.data.created) onChanged()
  }

  async function download(id: number | null) {
    const result = await api<IcsRow[]>('GET', '/api/calendar/ical' + (id === null ? '' : `?scheduleId=${id}`))
    if (!result.ok || !result.data) throw new Error(result.message || tr('내 일정을 읽지 못했습니다.'))
    if (!result.data.length) throw new Error(tr('내보낼 내 일정이 없습니다.'))
    const blob = new Blob([writeIcs(result.data)], { type: 'text/calendar;charset=utf-8' })
    const url = URL.createObjectURL(blob), link = document.createElement('a')
    try {
      link.href = url; link.download = id === null ? 'my-calendar.ics' : 'my-event.ics'
      document.body.appendChild(link); link.click()
    } finally { link.remove(); window.setTimeout(() => URL.revokeObjectURL(url), 1000) }
    setMessage(tr('{0}건의 .ics 다운로드를 요청했습니다.{1}', result.data.length, (result.data.length > MAX_ICS_EVENTS || blob.size > MAX_ICS_BYTES ? tr(' 이 파일은 한 번에 가져올 수 있는 한도를 초과합니다. 다시 가져올 때 파일을 나누세요.') : '')))
  }
  return <section aria-label={tr('캘린더 파일 교환')} className="tools-panel">
    <h3 className="tools-title">{tr('캘린더 파일 교환')}</h3>
    <p className="tools-hint">{tr('외부 계정 연결 없이 내 일정의 제목과 날짜·시간만 교환합니다. 메모·주소·링크·색·라벨·알림·공유 상태는 내보내지 않습니다. 앱의 반복 일정은 생성된 개별 날짜만 내보내며 반복 규칙은 포함하지 않습니다. 다운로드한 파일에는 비공개 일정의 제목도 있으니 보관과 전달에 주의하세요.')}</p>
    <fieldset disabled={busy} className="tools-card"><legend>{tr('내 일정 내보내기')}</legend>
      <div className="tools-actions">
        <button type="button" className="tools-secondary" onClick={() => void run(() => download(null))}>{tr('내 일정 전체 .ics')}</button>
        <button type="button" className="tools-secondary" disabled={scheduleId === null} onClick={() => void run(() => download(scheduleId))}>{tr('선택한 내 일정 .ics')}</button>
      </div>
    </fieldset>
    <fieldset disabled={busy} className="tools-card"><legend>{tr('로컬 .ics 가져오기')}</legend>
      <p className="tools-hint">{tr('UTF-8 파일 256 KiB·100건까지, 분당 가져오기 5회·내보내기 10회. 종일 날짜 및 서울·UTC의 분 단위 시간을 지원합니다. 반복, 사용자 정의 시간대, 시간대 없는 시각, 설명·참석자·알림 등 지원하지 않는 속성이 있으면 파일 전체를 거절합니다.')}</p>
      <label className="tools-file">{tr('검사할 파일 ')}<input type="file" accept=".ics,text/calendar" onChange={e => { const file = e.currentTarget.files?.[0]; e.currentTarget.value = ''; void run(() => selectFile(file)) }} /></label>
      {preview && preview.owner === getCurrentUserId() && <div className="tools-preview">
        <p className="tools-hint">{tr('{0}: {1}건. 같은 UID는 수정하지 않고 건너뜁니다. 새 일정은 모두 ‘나만 보기’로 저장합니다.', preview.name, preview.rows.length)}</p>
        <ul className="tools-hint">{preview.rows.slice(0, 3).map((r, i) => <li key={i}>{r.date} · {r.title}</li>)}</ul>
        <div className="tools-actions">
          <button type="button" className="tools-primary" onClick={() => void run(save)}>{tr('내 캘린더로 가져오기')}</button>
          <button type="button" className="tools-secondary" onClick={() => setPreview(null)}>{tr('취소')}</button>
        </div>
      </div>}
    </fieldset>
    <p role="status" className="tools-status">{busy ? tr('처리 중…') : message}</p>
    <h4 className="tools-title">{tr('인터넷 캘린더 구독')}</h4><p className="tools-hint">{tr('파일 교환은 한 번 복사하는 기능입니다. URL 구독, 자동 동기화, 공개 피드 발행은 지원하지 않습니다. 서버가 외부 주소를 열지 않습니다. 변경된 동일 UID는 자동 반영되지 않습니다. 외부에서 가져온 일정은 원래 UID 대신 지문으로 내보내므로 원본 앱에서는 새 일정으로 보일 수 있습니다.')}</p>
  </section>
}
