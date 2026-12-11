import { useEffect, useRef, useState } from 'react'
import { api, type User } from './api'
import { colorOf } from './labelColors'
import LabelSettings from './LabelSettings'
import GoogleAuth from './GoogleAuth'
import { letterLimit } from './letters'
import { createLatest } from './latest'
import type { LabelSetting, SettingsData } from './types'

// 설정에서 바꾸는 회원 정보의 칸
type UserFields = Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>

type Props = {
  // 닉네임·상황·쓰는 방식이 바뀌면 App 이 가진 회원 정보도 바꾼다. 그 요청이 바꾼 칸만 보낸다
  onMeChange: (id: number, fields: UserFields) => void
  onBack: () => void // "메뉴로" 버튼
}

// 설정 화면 (메뉴 > 설정). 처음에 GET /api/settings 로 필요한 것을 한 번에 받는다
function SettingsPage({ onMeChange, onBack }: Props) {
  const [data, setData] = useState<SettingsData | null>(null)
  const [loadError, setLoadError] = useState('')

  useEffect(() => {
    let cancelled = false
    async function load() {
      const result = await api<SettingsData>('GET', '/api/settings')
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        setData(result.data)
      } else {
        setLoadError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [])

  // 라벨 목록을 주는 요청(목록 다시 받기, 라벨 만들기·고치기·지우기·순서 바꾸기)의 순서표 (latest.ts)
  const labelOrder = useRef(createLatest())

  // 회원 정보의 한 칸이 바뀌었을 때: 이 화면과 App 둘 다, 그 칸만 바꾼다.
  // 예전에는 답에 든 회원 정보 전체로 바꿔서, 늦게 온 닉네임 답이 그사이 바꾼 쓰는 방식(팀)을 예전 값(혼자)으로 되돌렸다 (Codex 3차 4번)
  function patchUser(id: number, fields: UserFields) {
    setData((prev) => (prev && prev.user.id === id ? { ...prev, user: { ...prev.user, ...fields } } : prev))
    onMeChange(id, fields)
  }

  // 라벨 목록 답을 받았을 때. 그 뒤에 보낸 요청의 답이 이미 들어왔으면 이 답은 늦게 온 옛 목록이라 버린다 (독립 리뷰 C12).
  // 버린 답이 라벨을 바꾼 요청의 것이면, 먼저 들어온 목록에 그 바뀐 것이 빠졌을 수 있으므로 목록을 한 번 더 받아 온다
  function takeLabels(seq: number, labels: LabelSetting[], fromChange: boolean) {
    if (labelOrder.current.apply(seq)) {
      setData((prev) => prev && { ...prev, labels })
    } else if (fromChange) {
      reloadLabels()
    }
  }

  // 라벨 목록을 다시 받아 온다 (상황을 바꾸며 기본 라벨이 늘었을 때, 다른 탭에서 라벨이 바뀐 것을 알았을 때).
  // 받아 온 목록을 돌려준다 (라벨 관리가 "지금 값"으로 다시 묻거나 알려 줄 때 쓴다). 못 받으면 null
  async function reloadLabels(): Promise<LabelSetting[] | null> {
    const seq = labelOrder.current.next()
    const result = await api<SettingsData>('GET', '/api/settings')
    if (result.ok && result.data !== null) {
      takeLabels(seq, result.data.labels, false)
      return result.data.labels
    }
    return null
  }

  return (
    <>
      <div className="page-head">
        <div className="page-head-stack">
          <button type="button" className="text-button back-link" onClick={onBack}>
            ← 메뉴로
          </button>
          <h1>설정</h1>
        </div>
      </div>

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">불러오는 중...</p>}

      {data !== null && (
        <div className="settings">
          <NicknameForm user={data.user} onSaved={(user) => patchUser(user.id, { nickname: user.nickname })} />
          <PasswordForm />
          <GoogleAuth key={data.user.id} purpose="link" userId={data.user.id} />
          <SituationForm
            data={data}
            onSaved={(user) => patchUser(user.id, { situation: user.situation })}
            onLabelsAdded={reloadLabels}
          />
          <UseTypeForm data={data} onSaved={(user) => patchUser(user.id, { useType: user.useType })} />
          <EmailForm data={data} onSaved={(on) => setData((prev) => prev && { ...prev, emailNotify: on })} />
          <LabelSettings
            labels={data.labels}
            limit={data.labelLimit}
            nameMax={data.labelNameMax}
            nextSeq={() => labelOrder.current.next()}
            onChange={(seq, labels) => takeLabels(seq, labels, true)}
            onStale={reloadLabels}
          />
        </div>
      )}
    </>
  )
}

// 저장 결과를 보여 주는 두 줄 (오류는 빨간 글씨, 안내는 보통 글씨)
function Result({ error, status }: { error: string; status: string }) {
  return (
    <>
      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <p className="status" role="status">
        {status}
      </p>
    </>
  )
}

// 닉네임 바꾸기
function NicknameForm({ user, onSaved }: { user: User; onSaved: (user: User) => void }) {
  const [nickname, setNickname] = useState(user.nickname)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    const sent = nickname
    setBusy(true)
    setError('')
    setStatus('')
    const result = await api<User>('PUT', '/api/settings/nickname', { nickname: sent })
    setBusy(false)
    if (result.ok && result.data !== null) {
      const saved = result.data.nickname
      // 보낸 뒤에 칸에 더 쓴 글은 지우지 않는다. 보낸 글 그대로일 때만 서버가 저장한 모양(앞뒤 빈칸 뗌)으로 맞춘다 (Codex 3차 4번)
      setNickname((now) => (now === sent ? saved : now))
      setStatus('닉네임을 바꿨어요.')
      onSaved(result.data)
    } else {
      setError(result.message)
    }
  }

  return (
    <form className="panel" onSubmit={submit} noValidate>
      <h2>닉네임</h2>
      <p className="sub small">팀원들에게 보이는 이름이에요. 이메일({user.email})은 바꿀 수 없어요.</p>
      <label>
        닉네임 (1~20자)
        {/* 서버(SignupValidator)와 같은 셈으로 20자까지 (이모지도 한 글자, letters.ts 의 letterLimit) */}
        <input type="text" value={nickname} {...letterLimit(nickname, 20, setNickname)} />
      </label>
      <Result error={error} status={status} />
      <button type="submit" className="btn-primary" disabled={busy}>
        닉네임 저장
      </button>
    </form>
  )
}

// 비밀번호 바꾸기. 지금 비밀번호를 한 번 더 넣어야 한다
function PasswordForm() {
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    setError('')
    setStatus('')
    // 새 비밀번호 두 칸이 다르면 서버에 보내지 않는다
    if (next !== confirm) {
      setError('새 비밀번호와 확인이 서로 달라요.')
      return
    }
    setBusy(true)
    const result = await api<null>('PUT', '/api/settings/password', { currentPassword: current, newPassword: next })
    setBusy(false)
    if (result.ok) {
      setCurrent('')
      setNext('')
      setConfirm('')
      setStatus('비밀번호를 바꿨어요. 다음 로그인부터 새 비밀번호를 쓰세요.')
    } else {
      setError(result.message)
    }
  }

  return (
    <form className="panel" onSubmit={submit} noValidate>
      <h2>비밀번호</h2>
      <label>
        지금 비밀번호
        <input
          type="password"
          value={current}
          autoComplete="current-password"
          onChange={(event) => setCurrent(event.target.value)}
        />
      </label>
      <label>
        새 비밀번호 (8자 이상, 1234처럼 쉬운 것은 안 돼요)
        <input type="password" value={next} autoComplete="new-password" onChange={(event) => setNext(event.target.value)} />
      </label>
      <label>
        새 비밀번호 확인
        <input
          type="password"
          value={confirm}
          autoComplete="new-password"
          onChange={(event) => setConfirm(event.target.value)}
        />
      </label>
      <Result error={error} status={status} />
      <button type="submit" className="btn-primary" disabled={busy}>
        비밀번호 바꾸기
      </button>
    </form>
  )
}

// 내 상황 바꾸기 (+ 새 상황의 기본 라벨 더하기)
type SituationFormProps = {
  data: SettingsData
  onSaved: (user: User) => void
  onLabelsAdded: () => void
}

function SituationForm({ data, onSaved, onLabelsAdded }: SituationFormProps) {
  const [situation, setSituation] = useState(data.user.situation ?? '')
  const [addPresets, setAddPresets] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    setBusy(true)
    setError('')
    setStatus('')
    const result = await api<{ user: User; addedLabels: number; skippedForLimit: number }>(
      'PUT',
      '/api/settings/situation',
      { situation, addPresetLabels: addPresets },
    )
    setBusy(false)
    if (!result.ok || result.data === null) {
      setError(result.message)
      return
    }
    const { user, addedLabels, skippedForLimit } = result.data
    onSaved(user)
    let text = '상황을 바꿨어요.'
    if (addPresets) {
      text += addedLabels > 0 ? ` 기본 라벨 ${addedLabels}개를 더했어요.` : ' 더할 새 라벨은 없었어요.'
      if (skippedForLimit > 0) {
        text += ` 라벨이 ${data.labelLimit}개라서 ${skippedForLimit}개는 못 더했어요.`
      }
      if (addedLabels > 0) {
        onLabelsAdded()
      }
    }
    setStatus(text)
  }

  return (
    <form className="panel" onSubmit={submit} noValidate>
      <fieldset className="plain-fieldset">
        <legend>내 상황</legend>
        <div className="choices">
          {data.situations.map((option) => (
            <label key={option.code} className={situation === option.code ? 'choice on' : 'choice'}>
              <input
                type="radio"
                name="settings-situation"
                value={option.code}
                checked={situation === option.code}
                onChange={() => setSituation(option.code)}
              />
              <span className="choice-body">
                <span className="choice-name">{option.name}</span>
                <span className="choice-labels">
                  {option.labels.map((label) => {
                    const color = colorOf(label.color)
                    return (
                      <span key={label.name} className="mini-tag" style={{ background: color.bg, color: color.fg }}>
                        {label.name}
                      </span>
                    )
                  })}
                </span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>
      <label className="check">
        <input type="checkbox" checked={addPresets} onChange={(event) => setAddPresets(event.target.checked)} />
        고른 상황의 기본 라벨도 내 라벨에 더하기 (이미 있는 이름은 건너뛰어요)
      </label>
      <Result error={error} status={status} />
      <button type="submit" className="btn-primary" disabled={busy}>
        상황 저장
      </button>
    </form>
  )
}

// 쓰는 방식 (혼자 / 팀). 고르면 바로 저장한다
function UseTypeForm({ data, onSaved }: { data: SettingsData; onSaved: (user: User) => void }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  async function choose(useType: string) {
    setBusy(true)
    setError('')
    setStatus('')
    const result = await api<User>('PUT', '/api/settings/use-type', { useType })
    setBusy(false)
    if (result.ok && result.data !== null) {
      onSaved(result.data)
      setStatus('쓰는 방식을 바꿨어요.')
    } else {
      setError(result.message)
    }
  }

  return (
    <section className="panel" aria-labelledby="use-type-title">
      <h2 id="use-type-title">쓰는 방식</h2>
      <p className="sub small">팀에 들어가고 나가는 것은 팀 화면에서 해요. 여기서는 어떻게 쓸지만 적어 둬요.</p>
      {/* 지금 내 달력이 팀원에게 보이는지. "혼자 쓰기"를 골라도 팀에서 나가지지는 않으므로 분명히 알려 준다 */}
      <p className="notice-box">
        {data.teamName !== null
          ? `지금 '${data.teamName}' 팀에 들어가 있어서 팀원이 내 라벨과 일정(제목·시간)을 볼 수 있어요. ` +
            '"혼자 쓰기"를 골라도 공유는 멈추지 않아요. 공유를 멈추려면 팀 화면에서 "팀에서 나가기"를 눌러 주세요.'
          : '지금은 팀에 들어가 있지 않아서 내 달력은 나만 봐요.'}
      </p>
      <div className="segmented" role="radiogroup" aria-labelledby="use-type-title">
        {data.useTypes.map((option) => (
          <label key={option.code} className={data.user.useType === option.code ? 'segment on' : 'segment'}>
            <input
              type="radio"
              name="settings-use-type"
              value={option.code}
              checked={data.user.useType === option.code}
              disabled={busy}
              onChange={() => choose(option.code)}
            />
            {option.name}
          </label>
        ))}
      </div>
      <Result error={error} status={status} />
    </section>
  )
}

// 이메일 알림 켜기 / 끄기. 누르면 바로 저장한다
function EmailForm({ data, onSaved }: { data: SettingsData; onSaved: (on: boolean) => void }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  async function toggle(on: boolean) {
    setBusy(true)
    setError('')
    setStatus('')
    const result = await api<{ emailNotify: boolean; mailAvailable: boolean }>('PUT', '/api/settings/email-notify', {
      on,
    })
    setBusy(false)
    if (result.ok && result.data !== null) {
      onSaved(result.data.emailNotify)
      setStatus(result.data.emailNotify ? '이메일 알림을 켰어요.' : '이메일 알림을 껐어요.')
    } else {
      setError(result.message)
    }
  }

  return (
    <section className="panel" aria-labelledby="email-title">
      <h2 id="email-title">이메일 알림</h2>
      <label className="check">
        <input
          type="checkbox"
          checked={data.emailNotify}
          disabled={busy}
          onChange={(event) => toggle(event.target.checked)}
        />
        일정 알림을 이메일({data.user.email})로도 받기
      </label>
      <p className="sub small">
        켜면 가입한 이메일로 일정 제목과 시간이 가요. 이메일 주소가 정말 내 것인지는 확인하지 않으니, 주소가 맞는지 먼저 확인해 주세요.
      </p>
      {!data.mailAvailable && (
        <p className="notice-box">
          지금은 서버에서 메일을 보내지 않아요. 켜 두면 서버에서 메일 보내기를 시작한 뒤부터 받아요. 화면 오른쪽 위 종
          버튼 알림은 그대로 와요.
        </p>
      )}
      <Result error={error} status={status} />
    </section>
  )
}

export default SettingsPage
