import { useState } from 'react'
import { ACCOUNT_CHANGED, api } from './api'
import { COLOR_CHOICES, colorOf } from './labelColors'
import type { LabelList, LabelSetting } from './types'

type Props = {
  labels: LabelSetting[]
  limit: number // 최대 라벨 수
  nameMax: number // 라벨 이름 최대 글자 수
  nextSeq: () => number // 보내기 직전에 받는 순서 번호 (SettingsPage 의 라벨 목록 순서표)
  onChange: (seq: number, labels: LabelSetting[]) => void // 서버가 돌려준 바뀐 뒤의 라벨 목록을 그 요청의 순서 번호와 함께 알려 준다
  onStale: () => void // 다른 탭에서 라벨이 바뀐 것 같을 때 라벨 목록을 다시 받아 온다
}

// 설정의 "라벨 관리": 이름·색 바꾸기, 새로 만들기, 지우기, 순서 바꾸기
function LabelSettings({ labels, limit, nameMax, nextSeq, onChange, onStale }: Props) {
  // 고치고 있는 라벨 번호 (없으면 null)와 고치는 칸의 값
  const [editingId, setEditingId] = useState<number | null>(null)
  const [editName, setEditName] = useState('')
  const [editColor, setEditColor] = useState('blue')
  // 새 라벨 칸
  const [newName, setNewName] = useState('')
  const [newColor, setNewColor] = useState('blue')
  // 서버에 보내는 동안 true. 버튼을 여러 번 누르지 못하게 한다
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  // 서버에 보내고, 성공하면 돌려받은 목록으로 바꾼다. 성공하면 true
  async function send(method: 'POST' | 'PUT' | 'DELETE', path: string, body: unknown, done: string) {
    setBusy(true)
    setError('')
    setStatus('')
    const seq = nextSeq()
    const result = await api<LabelList>(method, path, body)
    setBusy(false)
    if (result.ok && result.data !== null) {
      onChange(seq, result.data.labels)
      setStatus(done)
      return true
    }
    setError(result.message)
    // 404(없는 라벨), 409(목록이 바뀜, 같은 이름, 20개)는 다른 탭에서 라벨이 바뀌었을 수 있다. 목록을 새로 받아 온다
    if ((result.status === 404 || result.status === 409) && result.code !== ACCOUNT_CHANGED) {
      onStale()
    }
    return false
  }

  function startEdit(label: LabelSetting) {
    setEditingId(label.id)
    setEditName(label.name)
    setEditColor(label.color)
    setError('')
    setStatus('')
  }

  async function saveEdit(event: { preventDefault: () => void }) {
    event.preventDefault()
    if (editingId === null) {
      return
    }
    const ok = await send('PUT', `/api/labels/${editingId}`, { name: editName, color: editColor }, '라벨을 고쳤어요.')
    if (ok) {
      setEditingId(null)
    }
  }

  async function remove(label: LabelSetting) {
    const more = label.dayCount > 0 ? `\n이 라벨을 붙인 날짜 ${label.dayCount}개에서도 라벨이 빠져요.` : ''
    if (!window.confirm(`'${label.name}' 라벨을 지울까요?${more}`)) {
      return
    }
    await send('DELETE', `/api/labels/${label.id}`, undefined, `'${label.name}' 라벨을 지웠어요.`)
  }

  // index 번째 라벨을 delta(-1 = 위로, 1 = 아래로)만큼 옮긴다
  async function move(index: number, delta: number) {
    const ids = labels.map((label) => label.id)
    const moving = ids[index]
    ids[index] = ids[index + delta]
    ids[index + delta] = moving
    await send('PUT', '/api/labels/order', { ids }, '순서를 바꿨어요.')
  }

  async function create(event: { preventDefault: () => void }) {
    event.preventDefault()
    const ok = await send('POST', '/api/labels', { name: newName, color: newColor }, '새 라벨을 만들었어요.')
    if (ok) {
      setNewName('')
    }
  }

  const full = labels.length >= limit

  return (
    <section className="panel" aria-labelledby="label-settings-title">
      <h2 id="label-settings-title">
        라벨 관리{' '}
        <span className="sub small">
          {labels.length} / {limit}
        </span>
      </h2>
      <p className="sub small">달력 날짜에 붙이는 라벨이에요. 순서는 캘린더의 라벨 고르기 순서와 같아요.</p>

      {labels.length === 0 && <p className="sub small">라벨이 없어요. 아래에서 새로 만들어 주세요.</p>}
      <ul className="label-list">
        {labels.map((label, index) => {
          const color = colorOf(label.color)
          if (label.id === editingId) {
            return (
              <li key={label.id} className="label-edit">
                <form onSubmit={saveEdit} noValidate>
                  <label>
                    이름 ({nameMax}자 이하)
                    <input
                      type="text"
                      value={editName}
                      maxLength={nameMax}
                      onChange={(event) => setEditName(event.target.value)}
                    />
                  </label>
                  <ColorPicker name={`edit-color-${label.id}`} value={editColor} onChange={setEditColor} />
                  <div className="button-row">
                    <button type="submit" className="btn-primary" disabled={busy}>
                      저장
                    </button>
                    <button type="button" className="btn-secondary" disabled={busy} onClick={() => setEditingId(null)}>
                      취소
                    </button>
                  </div>
                </form>
              </li>
            )
          }
          return (
            <li key={label.id}>
              <span className="tag inline" style={{ background: color.bg, color: color.fg }}>
                {label.name}
              </span>
              <span className="sub small label-days">{label.dayCount > 0 ? `날짜 ${label.dayCount}개` : '안 씀'}</span>
              <span className="label-actions">
                <button
                  type="button"
                  className="icon-button"
                  aria-label={`${label.name} 위로`}
                  disabled={busy || index === 0}
                  onClick={() => move(index, -1)}
                >
                  <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                    <path d="M6 15l6-6 6 6"></path>
                  </svg>
                </button>
                <button
                  type="button"
                  className="icon-button"
                  aria-label={`${label.name} 아래로`}
                  disabled={busy || index === labels.length - 1}
                  onClick={() => move(index, 1)}
                >
                  <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                    <path d="M6 9l6 6 6-6"></path>
                  </svg>
                </button>
                <button
                  type="button"
                  className="text-button"
                  aria-label={`${label.name} 고치기`}
                  disabled={busy}
                  onClick={() => startEdit(label)}
                >
                  고치기
                </button>
                <button
                  type="button"
                  className="text-button danger"
                  aria-label={`${label.name} 지우기`}
                  disabled={busy}
                  onClick={() => remove(label)}
                >
                  지우기
                </button>
              </span>
            </li>
          )
        })}
      </ul>

      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <p className="status" role="status">
        {status}
      </p>

      <form className="label-new" onSubmit={create} noValidate>
        <h3>새 라벨</h3>
        {full ? (
          <p className="sub small">라벨은 {limit}개까지 만들 수 있어요. 새로 만들려면 하나를 지워 주세요.</p>
        ) : (
          <>
            <label>
              이름 ({nameMax}자 이하)
              <input
                type="text"
                value={newName}
                maxLength={nameMax}
                placeholder="예: 야근, 운동"
                onChange={(event) => setNewName(event.target.value)}
              />
            </label>
            <ColorPicker name="new-label-color" value={newColor} onChange={setNewColor} />
            <button type="submit" className="btn-primary" disabled={busy}>
              만들기
            </button>
          </>
        )}
      </form>
    </section>
  )
}

// 색 고르기: 7가지 색 중 하나 (동그라미 + 이름)
function ColorPicker({ name, value, onChange }: { name: string; value: string; onChange: (color: string) => void }) {
  return (
    <fieldset className="color-picker">
      <legend>색</legend>
      <div className="color-choices">
        {COLOR_CHOICES.map((choice) => {
          const color = colorOf(choice.name)
          return (
            <label key={choice.name} className={value === choice.name ? 'color-choice on' : 'color-choice'}>
              <input
                type="radio"
                name={name}
                value={choice.name}
                checked={value === choice.name}
                onChange={() => onChange(choice.name)}
              />
              <span className="swatch" style={{ background: color.bg, borderColor: color.fg }} aria-hidden="true"></span>
              {choice.text}
            </label>
          )
        })}
      </div>
    </fieldset>
  )
}

export default LabelSettings
