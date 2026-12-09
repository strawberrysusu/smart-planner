import { useState } from 'react'
import { ACCOUNT_CHANGED, api, type ApiResult } from './api'
import { COLOR_CHOICES, colorOf } from './labelColors'
import type { LabelList, LabelSetting } from './types'

// 서버가 "화면이 본 것과 지금이 다르다"고 알려 줄 때의 이름 (서버의 LabelService 와 같아야 한다)
const DAY_COUNT_CHANGED = 'LABEL_DAYS_CHANGED'
const LABEL_CHANGED = 'LABEL_CHANGED'

type Props = {
  labels: LabelSetting[]
  limit: number // 최대 라벨 수
  nameMax: number // 라벨 이름 최대 글자 수
  nextSeq: () => number // 보내기 직전에 받는 순서 번호 (SettingsPage 의 라벨 목록 순서표)
  onChange: (seq: number, labels: LabelSetting[]) => void // 서버가 돌려준 바뀐 뒤의 라벨 목록을 그 요청의 순서 번호와 함께 알려 준다
  onStale: () => Promise<LabelSetting[] | null> // 라벨 목록을 다시 받아 온다 (받아 온 목록을 돌려준다. 못 받으면 null)
}

// 404(없는 라벨)·409(목록이 바뀜, 같은 이름, 20개, 화면이 본 것과 지금이 다름)는 다른 탭에서 라벨이 바뀌었을 수 있다는 뜻
function isStaleAnswer(result: ApiResult<unknown>) {
  return (result.status === 404 || result.status === 409) && result.code !== ACCOUNT_CHANGED
}

// 설정의 "라벨 관리": 이름·색 바꾸기, 새로 만들기, 지우기, 순서 바꾸기.
// 고치기·지우기·순서 바꾸기는 이 화면이 본 것(이름과 색, 붙은 날짜 수, 순서)을 같이 보낸다. 설정을 연 뒤 다른 화면에서 바뀌었으면
// 서버가 아무것도 바꾸지 않고 409 로 답하고, 이 화면은 목록을 다시 받아 지금 값을 보여 준 뒤 사람이 다시 고르게 한다 (Codex 3차 9·10번)
function LabelSettings({ labels, limit, nameMax, nextSeq, onChange, onStale }: Props) {
  // 고치고 있는 라벨 번호 (없으면 null)와 고치는 칸의 값
  const [editingId, setEditingId] = useState<number | null>(null)
  const [editName, setEditName] = useState('')
  const [editColor, setEditColor] = useState('blue')
  // 고치기 칸을 열 때 본 이름과 색 (저장할 때 같이 보낸다). 다른 화면에서 바뀌었다는 답을 받으면 지금 값으로 바꾸고 알려 준다
  const [editFrom, setEditFrom] = useState({ name: '', color: 'blue' })
  const [editNotice, setEditNotice] = useState('')
  // 새 라벨 칸
  const [newName, setNewName] = useState('')
  const [newColor, setNewColor] = useState('blue')
  // 서버에 보내는 동안 true. 버튼을 여러 번 누르지 못하게 한다
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  // 서버에 보내고, 성공하면 돌려받은 목록으로 바꾼다. 실패하면 까닭을 보여 준다. 서버의 답을 그대로 돌려준다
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
    } else {
      setError(result.message)
    }
    return result
  }

  function startEdit(label: LabelSetting) {
    setEditingId(label.id)
    setEditName(label.name)
    setEditColor(label.color)
    setEditFrom({ name: label.name, color: label.color })
    setEditNotice('')
    setError('')
    setStatus('')
  }

  async function saveEdit(event: { preventDefault: () => void }) {
    event.preventDefault()
    const id = editingId
    if (id === null) {
      return
    }
    const result = await send(
      'PUT',
      `/api/labels/${id}`,
      { name: editName, color: editColor, previousName: editFrom.name, previousColor: editFrom.color },
      '라벨을 고쳤어요.',
    )
    if (result.ok) {
      setEditingId(null)
      return
    }
    if (!isStaleAnswer(result)) {
      return
    }
    // 다른 화면에서 바뀌었다. 목록을 다시 받아, 고치기 칸에 쓴 값은 그대로 두고 "지금 값"을 알려 준다.
    // 그래도 이렇게 바꾸려면 한 번 더 저장하면 된다 (이번에는 지금 값을 본 것으로 보낸다). 라벨이 지워졌으면 칸을 닫는다
    const fresh = await onStale()
    const now = fresh?.find((label) => label.id === id)
    if (now === undefined) {
      if (fresh !== null) {
        setEditingId(null)
      }
      return
    }
    if (result.code === LABEL_CHANGED) {
      setEditFrom({ name: now.name, color: now.color })
      setEditNotice(`지금 값: '${now.name}', ${colorText(now.color)}. 그래도 위처럼 바꾸려면 다시 저장해 주세요.`)
    }
  }

  // 지우기. 확인 창에 "붙은 날짜 N개"를 보여 주고, 그 N 을 서버에 같이 보낸다.
  // 그사이 다른 화면에서 이 라벨을 붙인 날짜가 바뀌었으면 서버가 지우지 않고 409 로 답한다.
  // 그때는 목록을 다시 받아 새 숫자로 한 번 더 묻는다 (Codex 3차 9번)
  async function remove(label: LabelSetting) {
    let shown = label
    for (let round = 0; round < 3; round++) {
      const again = round > 0 ? '그사이 다른 화면에서 이 라벨을 붙인 날짜가 바뀌었어요.\n' : ''
      const more = shown.dayCount > 0 ? `\n이 라벨을 붙인 날짜 ${shown.dayCount}개에서도 라벨이 빠져요.` : ''
      if (!window.confirm(`${again}'${shown.name}' 라벨을 지울까요?${more}`)) {
        return
      }
      const result = await send(
        'DELETE',
        `/api/labels/${shown.id}?dayCount=${shown.dayCount}`,
        undefined,
        `'${shown.name}' 라벨을 지웠어요.`,
      )
      if (result.ok || !isStaleAnswer(result)) {
        return
      }
      const fresh = await onStale()
      const now = fresh?.find((item) => item.id === shown.id)
      if (result.code !== DAY_COUNT_CHANGED || now === undefined) {
        return
      }
      shown = now
    }
  }

  // index 번째 라벨을 delta(-1 = 위로, 1 = 아래로)만큼 옮긴다. 이 화면이 보던 순서를 같이 보낸다
  async function move(index: number, delta: number) {
    const previousIds = labels.map((label) => label.id)
    const ids = [...previousIds]
    const moving = ids[index]
    ids[index] = ids[index + delta]
    ids[index + delta] = moving
    const result = await send('PUT', '/api/labels/order', { ids, previousIds }, '순서를 바꿨어요.')
    if (isStaleAnswer(result)) {
      onStale()
    }
  }

  async function create(event: { preventDefault: () => void }) {
    event.preventDefault()
    const result = await send('POST', '/api/labels', { name: newName, color: newColor }, '새 라벨을 만들었어요.')
    if (result.ok) {
      setNewName('')
    } else if (isStaleAnswer(result)) {
      onStale()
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
                  {editNotice !== '' && <p className="notice-box">{editNotice}</p>}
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

// 색 이름(blue)을 화면 글자(파랑)로
function colorText(name: string) {
  return COLOR_CHOICES.find((choice) => choice.name === name)?.text ?? name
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
