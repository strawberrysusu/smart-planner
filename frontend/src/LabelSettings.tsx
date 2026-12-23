import { useEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api, type ApiResult } from './api'
import { COLOR_CHOICES, colorOf } from './labelColors'
import { letterLimit } from './letters'
import type { LabelList, LabelSetting } from './types'
import { confirmDialog } from './ui/confirmDialog'
import { tr, trPreset } from './i18n'
import { takeRewardSettingsJump } from './rewardSettingsJump'

const DAY_COUNT_CHANGED = 'LABEL_DAYS_CHANGED'
const LABEL_CHANGED = 'LABEL_CHANGED'

type Props = {
  labels: LabelSetting[]
  other: LabelSetting
  limit: number
  nameMax: number
  nextSeq: () => number
  onChange: (seq: number, list: LabelList) => void
  onStale: () => Promise<LabelSetting[] | null>
}

function usage({ dayCount, scheduleCount }: LabelSetting) {
  return [dayCount && tr('날짜 {0}개', dayCount), scheduleCount && tr('일정 {0}건', scheduleCount)]
    .filter(Boolean).join(' · ')
}

function isStaleAnswer(result: ApiResult<unknown>) {
  return (result.status === 404 || result.status === 409) && result.code !== ACCOUNT_CHANGED
}

function LabelSettings({ labels, other, limit, nameMax, nextSeq, onChange, onStale }: Props) {
  // 이슬 팝업의 '라벨 점수 변경'으로 왔으면 이 칸까지 내려와요
  const box = useRef<HTMLElement | null>(null)
  useEffect(() => {
    if (takeRewardSettingsJump()) box.current?.scrollIntoView({ block: 'start', behavior: 'smooth' })
  }, [])
  const [editingId, setEditingId] = useState<number | null>(null)
  const [editName, setEditName] = useState('')
  const [editColor, setEditColor] = useState('blue')
  const [editFrom, setEditFrom] = useState({ name: '', color: 'blue' })
  const [editNotice, setEditNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  async function send(method: 'PUT' | 'DELETE', path: string, body: unknown, done: string) {
    setBusy(true)
    setError('')
    setStatus('')
    const seq = nextSeq()
    const result = await api<LabelList>(method, path, body)
    setBusy(false)
    if (result.ok && result.data !== null) {
      onChange(seq, result.data)
      setStatus(done)
    } else {
      setError(result.message)
    }
    return result
  }

  function startEdit(label: LabelSetting) {
    setEditingId(label.id)
    setEditName(trPreset(label.name))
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
      { name: editName === trPreset(editFrom.name) ? editFrom.name : editName, color: editColor, previousName: editFrom.name, previousColor: editFrom.color },
      tr('라벨을 고쳤어요.'),
    )
    if (result.ok) {
      setEditingId(null)
      return
    }
    if (!isStaleAnswer(result)) {
      return
    }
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
      setEditNotice(tr('지금 값: \'{0}\', {1}. 그래도 위처럼 바꾸려면 다시 저장해 주세요.', trPreset(now.name), colorText(now.color)))
    }
  }

  async function remove(label: LabelSetting) {
    let shown = label
    for (let round = 0; round < 3; round++) {
      const again = round > 0 ? tr('그사이 이 라벨의 사용 횟수가 바뀌었어요.\n') : ''
      const counts = usage(shown)
      const more = counts ? '\n' + counts : ''
      const confirmed = await confirmDialog({
        message: tr('{0}\'{1}\' 라벨을 지울까요?{2}', again, trPreset(shown.name), more)
          + tr('\n이 라벨을 따로 정한 일정은 그 날짜의 라벨을 따라가요. 반복 일정은 그대로예요.'),
        confirmLabel: tr('삭제'),
        cancelLabel: tr('취소'),
        danger: true,
      })
      if (!confirmed) {
        return
      }
      const result = await send(
        'DELETE',
        `/api/labels/${shown.id}?dayCount=${shown.dayCount}`
          + (shown.scheduleCount == null ? '' : `&scheduleCount=${shown.scheduleCount}`),
        undefined,
        tr('\'{0}\' 라벨을 지웠어요.', trPreset(shown.name)),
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

  async function changeReward(label: LabelSetting, reward: number) {
    const result = await send('PUT', `/api/labels/${label.id}/spoon`, { reward }, tr('\'{0}\' 활동 점수를 {1}점으로 바꿨어요.', trPreset(label.name), reward))
    if (isStaleAnswer(result)) {
      onStale()
    }
  }

  async function move(index: number, delta: number) {
    const previousIds = labels.map((label) => label.id)
    const ids = [...previousIds]
    const moving = ids[index]
    ids[index] = ids[index + delta]
    ids[index + delta] = moving
    const result = await send('PUT', '/api/labels/order', { ids, previousIds }, tr('순서를 바꿨어요.'))
    if (isStaleAnswer(result)) {
      onStale()
    }
  }

  function rewardSelect(label: LabelSetting) {
    return (
      <select
        className="label-reward"
        aria-label={tr('{0} 완료 보상', trPreset(label.name))}
        value={label.spoonReward}
        disabled={busy}
        onChange={(e) => changeReward(label, Number(e.target.value))}
      >
        {Array.from({ length: label.spoonMax - label.spoonMin + 1 }, (_, i) => label.spoonMin + i).map((reward) => (
          <option key={reward} value={reward}>
            {tr('활동 {0}점', reward)}
          </option>
        ))}
      </select>
    )
  }

  return (
    <section ref={box} className="panel scroll-mt-4" aria-labelledby="label-settings-title">
      <div className="label-title">
        <h2 id="label-settings-title">
          {tr('라벨 관리 ')}
          <span className="sub small">
            {labels.length} / {limit}
          </span>
        </h2>
        {/* 키보드로도 설명을 열 수 있도록 버튼이 포커스를 받아야 한다. */}
        <span className="label-help">
          <button type="button" aria-label={tr('활동 점수 설명')} aria-describedby="label-help-text">?</button>
          <span role="tooltip" id="label-help-text">{tr('활동 점수는 하루 목표와 비교해요. 하루 최대 새싹 100개를 받아요.')}</span>
        </span>
      </div>
      <p className="sub small">{tr('여기서 정한 순서대로 캘린더에 라벨이 표시돼요.')}</p>
      <p className="sub small">{tr('바꾼 활동 점수는 새 일정부터 적용돼요.')}</p>
      <p className="sub small">{tr('캘린더에서 ‘기타’를 선택하면 날짜별로 이름과 색상을 지정할 수 있어요.')}</p>

      {labels.length === 0 && <p className="sub small">{tr('저장된 라벨이 없어요.')}</p>}
      <ul className="label-list">
        {labels.map((label, index) => {
          const color = colorOf(label.color)
          if (label.id === editingId) {
            return (
              <li key={label.id} className="label-edit">
                <form onSubmit={saveEdit} noValidate>
                  <label>
                    {tr('이름 ({0}자 이하)', nameMax)}
                    <input type="text" value={editName} {...letterLimit(editName, nameMax, setEditName)} />
                  </label>
                  <ColorPicker name={`edit-color-${label.id}`} value={editColor} onChange={setEditColor} />
                  {editNotice !== '' && <p className="notice-box">{editNotice}</p>}
                  <div className="button-row">
                    <button type="submit" className="btn-primary" disabled={busy}>
                      {tr('저장')}
                    </button>
                    <button type="button" className="btn-secondary" disabled={busy} onClick={() => setEditingId(null)}>
                      {tr('취소')}
                    </button>
                  </div>
                </form>
              </li>
            )
          }
          return (
            <li key={label.id}>
              <span className="tag inline" style={{ background: color.bg, color: color.fg }}>
                {trPreset(label.name)}
              </span>
              <span className="sub small label-days">{usage(label) || tr('안 씀')}</span>
              {rewardSelect(label)}
              <span className="label-actions">
                <button
                  type="button"
                  className="icon-button"
                  aria-label={tr('{0} 위로', trPreset(label.name))}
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
                  aria-label={tr('{0} 아래로', trPreset(label.name))}
                  disabled={busy || index === labels.length - 1}
                  onClick={() => move(index, 1)}
                >
                  <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
                    <path d="M6 9l6 6 6-6"></path>
                  </svg>
                </button>
                <button
                  type="button"
                  className="icon-button"
                  aria-label={tr('{0} 고치기', trPreset(label.name))}
                  title={tr('고치기')}
                  disabled={busy}
                  onClick={() => startEdit(label)}
                >
                  <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                    edit
                  </span>
                </button>
                <button
                  type="button"
                  className="icon-button danger"
                  aria-label={tr('{0} 지우기', trPreset(label.name))}
                  title={tr('지우기')}
                  disabled={busy}
                  onClick={() => remove(label)}
                >
                  <span className="material-symbols-outlined text-[18px]" aria-hidden="true">
                    delete
                  </span>
                </button>
              </span>
            </li>
          )
        })}
        {/* 내 라벨에 ‘기타’가 있으면 그 행에서 보상을 설정하므로 중복 표시하지 않는다. */}
        {!labels.some((label) => label.name === other.name) && (
          <li>
            <span className="tag inline" style={{ background: colorOf(other.color).bg, color: colorOf(other.color).fg }}>
              {trPreset(other.name)}
            </span>
            <span className="sub small label-days">{tr('직접 이름을 적은 라벨')}</span>
            {rewardSelect(other)}
            {/* 위 줄들의 버튼 네 개 자리만큼 비워 점수 칸을 한 줄로 맞춘다. */}
            <span className="hidden w-[188px] sm:block" aria-hidden="true" />
          </li>
        )}
      </ul>

      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <p className="status" role="status">
        {status}
      </p>
    </section>
  )
}

function colorText(name: string) {
  return tr(COLOR_CHOICES.find((choice) => choice.name === name)?.text ?? name)
}

function ColorPicker({ name, value, onChange }: { name: string; value: string; onChange: (color: string) => void }) {
  return (
    <fieldset className="color-picker">
      <legend>{tr('색')}</legend>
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
              {tr(choice.text)}
            </label>
          )
        })}
      </div>
    </fieldset>
  )
}

export default LabelSettings
