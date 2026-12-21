// 이 파일 한눈에 보기: LabelSettings.tsx
// ==========================================================================
// [설정에서 '운동' 라벨을 '헬스'로 고쳐 보기]
// SettingsPage가 라벨 목록을 주면 이 화면이 한 줄씩 그려요. 고치기 → startEdit에서 '운동'을
// 읽고, 입력 칸에 '헬스'를 적고 저장 → saveEdit에서 두 이름을 함께 보내요.
// 서버의 LabelController와 LabelService가 그사이에 다른 탭에서 이름이나 색을 바꿨는지 봐요.
// 성공하면 서버가 보내 준 목록을 SettingsPage에 알려요.
//
// [여기서 쓰는 두 종류의 번호]
// 라벨 번호(id)는 '어떤 라벨인가'를 정하고, 요청 순서 번호(seq)는 '두 답 중 어느 쪽이 나중에
// 보낸 요청인가'를 정해요. 라벨을 위아래로 옮겨도 id는 바뀌지 않아요.
// ==========================================================================

import { useEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api, type ApiResult } from './api'
import { COLOR_CHOICES, colorOf } from './labelColors'
import { letterLimit } from './letters'
import type { LabelList, LabelSetting } from './types'
import { confirmDialog } from './ui/confirmDialog'
import { tr, trPreset } from './i18n'
import { takeRewardSettingsJump } from './rewardSettingsJump'

// 서버가 "화면이 본 것과 지금이 다르다"고 알려 줄 때의 이름 (서버의 LabelService 와 같아야 한다)
const DAY_COUNT_CHANGED = 'LABEL_DAYS_CHANGED'
const LABEL_CHANGED = 'LABEL_CHANGED'

// Props는 부모인 SettingsPage에서 넘겨주는 값과 함수들이에요. []는 여러 항목을 담은 배열,
// () => number는 부르면 숫자를 주는 함수, Promise는 기다려서 결과를 얻는 작업이에요.
type Props = {
  labels: LabelSetting[]
  other: LabelSetting
  limit: number // 최대 라벨 수
  nameMax: number // 라벨 이름 최대 글자 수
  nextSeq: () => number // 보내기 직전에 받는 순서 번호 (SettingsPage 의 라벨 목록 순서표)
  onChange: (seq: number, list: LabelList) => void
  onStale: () => Promise<LabelSetting[] | null> // 라벨 목록을 다시 받아 온다 (받아 온 목록을 돌려준다. 못 받으면 null)
}

function usage({ dayCount, scheduleCount }: LabelSetting) {
  return [dayCount && tr('날짜 {0}개', dayCount), scheduleCount && tr('일정 {0}건', scheduleCount)]
    .filter(Boolean).join(' · ')
}

// 404(없는 라벨)·409(목록이 바뀜, 같은 이름, 화면이 본 것과 지금이 다름)는 다른 탭에서 라벨이 바뀌었을 수 있다는 뜻
// 계정 자체가 바뀐 경우에는 App에서 다시 확인해요. 라벨 목록만 다시 받는 경우와 구분해요.
function isStaleAnswer(result: ApiResult<unknown>) {
  return (result.status === 404 || result.status === 409) && result.code !== ACCOUNT_CHANGED
}

function LabelSettings({ labels, other, limit, nameMax, nextSeq, onChange, onStale }: Props) {
  // 이슬 팝업의 '목표 이슬 변경'으로 왔으면 이 칸까지 내려와요
  const box = useRef<HTMLElement | null>(null)
  useEffect(() => {
    if (takeRewardSettingsJump()) box.current?.scrollIntoView({ block: 'start', behavior: 'smooth' })
  }, [])
  // 고치고 있는 라벨 번호 (없으면 null)와 고치는 칸의 값
  // useState가 돌려준 첫 값은 현재 편집 중인 라벨 번호, 두 번째는 그 번호를 바꾸는 함수예요.
  // number | null은 '번호가 있거나 아직 편집을 시작하지 않음'을 뜻해요.
  const [editingId, setEditingId] = useState<number | null>(null)
  const [editName, setEditName] = useState('')
  const [editColor, setEditColor] = useState('blue')
  // 고치기 칸을 열 때 본 이름과 색 (저장할 때 같이 보낸다). 다른 화면에서 바뀌었다는 답을 받으면 지금 값으로 바꾸고 알려 준다
  // editFrom은 '처음 본 값', editName과 editColor는 '지금 쓰는 값'이에요.
  // 입력할 때 처음 본 값까지 바꾸면 두 값을 대조할 기준이 사라져요.
  const [editFrom, setEditFrom] = useState({ name: '', color: 'blue' })
  const [editNotice, setEditNotice] = useState('')
  // 서버에 보내는 동안 true. 버튼을 여러 번 누르지 못하게 한다
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  // 서버에 보내고, 성공하면 돌려받은 목록으로 바꾼다. 실패하면 까닭을 보여 준다. 서버의 답을 그대로 돌려준다
  // 수정·정렬(PUT), 지우기(DELETE)가 같이 쓰는 요청 함수예요.
  // path는 주소, body는 보낼 내용, done은 성공했을 때 보여 줄 문장이에요.
  async function send(method: 'PUT' | 'DELETE', path: string, body: unknown, done: string) {
    setBusy(true)
    setError('')
    setStatus('')
    // 부모에게 순서 번호를 받아 두고 await로 답을 기다려요. 그동안 busy가 참이라 중복 클릭을 막아요.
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

  // 고치기를 누른 줄의 번호와 값을 편집 칸에 복사해요. 아직 서버에서 바뀐 내용은 없어요.
  function startEdit(label: LabelSetting) {
    setEditingId(label.id)
    // 기본 라벨은 고른 언어의 이름을 보여 줘요. 이름을 그대로 두고 저장하면 아래 saveEdit가 원래 이름을 보내요.
    setEditName(trPreset(label.name))
    setEditColor(label.color)
    setEditFrom({ name: label.name, color: label.color })
    setEditNotice('')
    setError('')
    setStatus('')
  }

  // 편집 폼을 제출한 경우예요. preventDefault()로 페이지 이동을 막아요.
  // 열려 있는 편집 칸이 없으면 보낼 라벨 번호도 없으니 return으로 끝내요.
  async function saveEdit(event: { preventDefault: () => void }) {
    event.preventDefault()
    const id = editingId
    if (id === null) {
      return
    }
    // 예를 들어 3번이라면 PUT /api/labels/3에 새 이름·색과 편집을 시작할 때의 이름·색을 보내요.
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
    // 다른 화면에서 바뀌었다. 목록을 다시 받아, 고치기 칸에 쓴 값은 그대로 두고 "지금 값"을 알려 준다.
    // 그래도 이렇게 바꾸려면 한 번 더 저장하면 된다 (이번에는 지금 값을 본 것으로 보낸다). 라벨이 지워졌으면 칸을 닫는다
    const fresh = await onStale()
    // ?.는 목록을 못 받았으면 find를 건너뛰어요. 새 목록을 받았는데 해당 번호가 없다면
    // 삭제된 걸로 보고 닫아요. 조회에 실패한 경우까지 삭제로 오해하지 않도록 fresh를 다시 확인해요.
    const now = fresh?.find((label) => label.id === id)
    if (now === undefined) {
      if (fresh !== null) {
        setEditingId(null)
      }
      return
    }
    if (result.code === LABEL_CHANGED) {
      // 서버의 최신 값만 비교 기준으로 바꿔요. 사용자가 입력한 editName과 editColor는 유지해요.
      setEditFrom({ name: now.name, color: now.color })
      setEditNotice(tr('지금 값: \'{0}\', {1}. 그래도 위처럼 바꾸려면 다시 저장해 주세요.', trPreset(now.name), colorText(now.color)))
    }
  }

  // 지우기. 확인 창에 "붙은 날짜 N개"를 보여 주고, 그 N 을 서버에 같이 보낸다.
  // 그사이 다른 화면에서 이 라벨을 붙인 날짜 수가 바뀌었다면 서버가 지우지 않고 409로 답해요.
  // 그때는 목록을 다시 받아 새 숫자로 한 번 더 묻는다 (Codex 3차 9번)
  async function remove(label: LabelSetting) {
    let shown = label
    // 최대 세 번 확인해요. 0부터 시작해 첫 확인이고, 1과 2에서는 숫자가 바뀌었다고도 알려요.
    // 매번 사용자가 확인해야 지워요. 취소를 누르면 아래 요청까지 가지 않아요.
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
      // 예를 들어 3번 라벨이 다섯 날짜에 붙었다면 /api/labels/3?dayCount=5예요.
      // 여기서 맞춰 보는 값은 날짜의 개수예요. 같은 개수 안에서 어떤 날짜가 바뀌었는지까지 보내진 않아요.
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
      // 다시 받은 목록에 같은 번호가 있고 응답 이유가 날짜 수 변경일 때만 새 정보로 다시 물어봐요.
      const fresh = await onStale()
      const now = fresh?.find((item) => item.id === shown.id)
      if (result.code !== DAY_COUNT_CHANGED || now === undefined) {
        return
      }
      shown = now
    }
  }

  async function changeReward(label: LabelSetting, reward: number) {
    const result = await send('PUT', `/api/labels/${label.id}/spoon`, { reward }, tr('\'{0}\' 보상을 {1}이슬로 바꿨어요.', trPreset(label.name), reward))
    if (isStaleAnswer(result)) {
      onStale()
    }
  }

  // index 번째 라벨을 delta(-1 = 위로, 1 = 아래로)만큼 옮긴다. 이 화면이 보던 순서를 같이 보낸다
  async function move(index: number, delta: number) {
    // 예를 들어 [3, 7, 9]에서 7을 위로 보내면 index는 1, delta는 -1이에요.
    // map으로 원래 번호 목록을 만들고 [...previousIds]로 복사해서 새 목록의 두 자리만 바꿔요.
    // 서버에는 원래 순서와 [7, 3, 9]를 같이 보내요. 배열의 자리는 0부터 세요.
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
            {tr('보상 {0}이슬', reward)}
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
          <button type="button" aria-label={tr('보상 이슬 설명')} aria-describedby="label-help-text">?</button>
          <span role="tooltip" id="label-help-text">{tr('중요한 일정일수록 보상 이슬을 높게 정해 보세요! (일주일에 최대 50이슬)')}</span>
        </span>
      </div>
      <p className="sub small">{tr('여기서 정한 순서대로 캘린더에 라벨이 표시돼요.')}</p>
      <p className="sub small">{tr('일정에 라벨을 붙이고 완료하면 보상 이슬을 받아요. 바꾼 보상은 새로 만드는 일정부터 적용돼요.')}</p>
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
                    {/* 서버와 같은 셈으로 nameMax 자까지 (이모지도 한 글자, letters.ts 의 letterLimit) */}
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

// 색 이름(blue)을 화면 글자(파랑)로
function colorText(name: string) {
  // find로 코드가 맞는 색을 찾아요. ?.로 이름을 꺼내되 못 찾으면 ?? 뒤의 원래 코드를 보여 줘요.
  return tr(COLOR_CHOICES.find((choice) => choice.name === name)?.text ?? name)
}

// 색 고르기: 7가지 색 중 하나 (동그라미 + 이름)
function ColorPicker({ name, value, onChange }: { name: string; value: string; onChange: (color: string) => void }) {
  // 같은 name을 가진 radio 버튼 중 하나만 고를 수 있고, 선택하면 onChange로 색 이름을 돌려줘요.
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
