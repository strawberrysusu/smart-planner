// 이 파일 한눈에 보기: SettingsPage.tsx
// ==========================================================================
// [메뉴의 설정 화면을 따라가는 방법]
// 계정 설정에서 본인 확인을 마치면 이 화면이 GET /api/settings로 회원 정보와 선택지를 받아요.
// 아래쪽에서 NicknameForm, PasswordForm처럼 작은 화면들로 나눠 보여 줘요.
// 예를 들어 닉네임을 '라떼'로 바꾸면 NicknameForm의 submit이 저장을 부탁해요.
// 성공한 뒤에만 onSaved → patchUser → onMeChange 순서로 달력 쪽 회원 정보까지 바꿔요.
//
// [어디에서 답을 찾나요?]
// 닉네임·비밀번호·상황·쓰는 방식·이메일을 받는 서버 코드는 settings/SettingsController.java예요.
// 위쪽의 CalendarPreferences는 언어·달력·알림·접근성 선택을 settingsPreferences.ts에 저장해요.
// 라벨 관리의 자세한 동작은 LabelSettings.tsx, Google 계정 연결은 GoogleAuth.tsx에 있어요.
// 각 영역은 자기 저장 버튼과 결과를 따로 관리해요. 닉네임 오류를 메일 설정 아래에서 찾을 필요가 없어요.
// ==========================================================================

// 컴포넌트는 화면 일부를 그리는 함수예요. import로 다른 화면과 도구를 가져오고,
// type이 붙은 이름은 어떤 칸에 어떤 값을 넣을 수 있는지 검사하는 데 써요.
import { useEffect, useRef, useState } from 'react'
import { api, type User } from './api'
import SettingsReauth from './SettingsReauth'
import { clearSettingsProof, hasSettingsProof } from './settingsProof'
import CalendarPreferences from './CalendarPreferences'
import { colorOf } from './labelColors'
import LabelSettings from './LabelSettings'
import GoogleAuth from './GoogleAuth'
import InterviewPage from './InterviewPage'
import { settingsText } from './settingsI18n'
import { useSettingsPreferences } from './settingsPreferences'
import { useNicknameInput } from './useNicknameInput'
import { prepareVocaLogin } from './vocaLogin'
import { createLatest } from './latest'
import type { LabelSetting, SettingsData } from './types'
import { tr, trPreset } from './i18n'

// 설정에서 바꾸는 회원 정보의 칸
// Pick은 User에서 세 칸을 고르고 Partial은 그중 일부만 채워도 된다는 뜻이에요.
// 그래서 { nickname: '라떼' }만 넘길 수 있어요. 이메일이나 비밀번호는 이 통로로 바꾸지 않아요.
type UserFields = Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>

// 이 화면을 여는 곳에서 받을 재료예요. () => void는 호출할 때 인자도 돌려받을 값도 없는 함수예요.
type Props = {
  // 닉네임·상황·쓰는 방식이 바뀌면 App 이 가진 회원 정보도 바꾼다. 그 요청이 바꾼 칸만 보낸다
  onMeChange: (id: number, fields: UserFields) => void
  onBack: () => void
}

type SettingsMenuProps = Props & {
  onLogout: () => void
  vocaUrl: string
}

function SettingsPage({ onMeChange, onBack, onLogout, vocaUrl }: SettingsMenuProps) {
  const [view, setView] = useState<'menu' | 'account' | 'interview' | 'verify' | 'expired'>('menu')
  const [passwordChanged, setPasswordChanged] = useState(false)
  const accountButton = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    function expire() {
      setView(current => current === 'account' ? 'expired' : current)
    }
    window.addEventListener('settings-proof-expired', expire)
    return () => window.removeEventListener('settings-proof-expired', expire)
  }, [])

  function openAccount() {
    setPasswordChanged(false)
    setView(hasSettingsProof() ? 'account' : 'verify')
  }

  function passwordSaved() {
    clearSettingsProof()
    setPasswordChanged(true)
    setView('menu')
  }

  const backToSettings = () => setView('menu')
  // 언어 선택은 이 화면 위쪽의 CalendarPreferences가 바꿔요. 같은 값을 여기서도 읽어
  // 제목·계정·학습 같은 바깥 문장을 그 언어로 그려요.
  const { preferences } = useSettingsPreferences()
  const t = settingsText(preferences.language)

  if (view === 'account') {
    return <AccountSettings onMeChange={onMeChange} onBack={backToSettings} onPasswordSaved={passwordSaved} />
  }
  if (view === 'interview') return <InterviewPage onBack={backToSettings} backLabel={t.backLabel} />

  return (
    <section className="settings-menu" aria-labelledby="settings-title">
      <header className="settings-hero">
        <button type="button" autoFocus={!passwordChanged} className="back-link" onClick={onBack}>
          <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
            <path d="M19 12H5M11 18l-6-6 6-6"></path>
          </svg>
          {t.backLabel}
        </button>
        <p className="settings-eyebrow">{t.eyebrow}</p>
        <h1 id="settings-title">{t.title}</h1>
        <p className="settings-lead">{t.lead}</p>
      </header>

      {/* 언어·달력·알림·접근성은 한 칸씩 고르면 이 브라우저에 바로 저장돼요. */}
      <CalendarPreferences />

      <h2 id="account-title" className="settings-group-title">
        {t.accountGroup}
      </h2>
      {passwordChanged && (
        <p className="notice-box" role="status">{tr('비밀번호를 바꿨어요. 다음 로그인부터 새 비밀번호를 쓰세요.')}</p>
      )}
      <button ref={accountButton} type="button" className="settings-row" autoFocus={passwordChanged} onClick={openAccount}>
        <span className="material-symbols-outlined" aria-hidden="true">manage_accounts</span>
        <span className="settings-row-body">
          {t.accountTitle}<small>{t.accountHint}</small>
        </span>
        <span className="material-symbols-outlined" aria-hidden="true">chevron_right</span>
      </button>

      {(view === 'verify' || view === 'expired') && (
        <SettingsReauth
          expired={view === 'expired'}
          onSuccess={() => setView('account')}
          onCancel={() => {
            backToSettings()
            accountButton.current?.focus()
          }}
        />
      )}

      <h2 id="learning-title" className="settings-group-title">
        {t.learningGroup}
      </h2>
      <nav aria-labelledby="learning-title" className="settings-link-list">
        <button type="button" className="settings-row" onClick={() => setView('interview')}>
          <span className="material-symbols-outlined" aria-hidden="true">record_voice_over</span>
          <span className="settings-row-body">{t.interview}</span>
          <span className="material-symbols-outlined" aria-hidden="true">chevron_right</span>
        </button>
        {vocaUrl && (
          <a className="settings-row" href={vocaUrl} onClick={prepareVocaLogin} onAuxClick={prepareVocaLogin} target="_blank" rel="noopener noreferrer" title={t.openInNewTab}>
            <span className="material-symbols-outlined" aria-hidden="true">menu_book</span>
            <span className="settings-row-body">{t.vocabulary}</span>
            <span className="material-symbols-outlined" aria-hidden="true">open_in_new</span>
          </a>
        )}
        <a className="settings-row" href="/java-practice.html" target="_blank" rel="noopener noreferrer" title={t.openInNewTab}>
          <span className="material-symbols-outlined" aria-hidden="true">code</span>
          <span className="settings-row-body">{t.java}</span>
          <span className="material-symbols-outlined" aria-hidden="true">open_in_new</span>
        </a>
      </nav>

      <button type="button" className="settings-row settings-logout" onClick={onLogout}>
        <span className="material-symbols-outlined" aria-hidden="true">logout</span>
        <span className="settings-row-body">{t.logout}</span>
      </button>
    </section>
  )
}

function AccountSettings({ onMeChange, onBack, onPasswordSaved }: Props & { onPasswordSaved: () => void }) {
  // 계정 입력 화면은 아직 한국어 폼을 써요. 고른 언어가 한국어가 아니면 그 사실을 위에서 알려 줘요.
  const { preferences } = useSettingsPreferences()
  const t = settingsText(preferences.language)
  // useState는 지금 값과 바꾸는 함수를 한 쌍으로 줘요. 처음의 null은 아직 답을 못 받은 상태예요.
  // setData가 새 값을 넣어 주면 React가 이 함수를 다시 불러 실제 입력 칸을 그려요.
  const [data, setData] = useState<SettingsData | null>(null)
  const [loadError, setLoadError] = useState('')

  // useEffect는 화면을 그린 다음 할 일을 등록해요. 끝의 []가 비어 있어 글자를 입력할 때마다
  // 설정을 다시 받지 않아요. 비동기 작업은 안쪽의 async 함수에 맡겨요.
  useEffect(() => {
    let cancelled = false
    async function load() {
      // api<SettingsData>는 어떤 모양의 답을 기대하는지 적은 거예요. await로 응답을 기다려요.
      // 서버가 실패를 알려 주면 설정을 비어 있는 값으로 만들지 않고 이유를 loadError에 보여 줘요.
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
    // 화면을 닫을 때 이 함수를 실행해요. 이미 보낸 요청이 나중에 돌아와도 위에서 멈추게 해요.
    return () => {
      cancelled = true
    }
  }, [])

  // 라벨 목록을 주는 요청(목록 다시 받기, 라벨 고치기·지우기·순서 바꾸기)의 순서표 (latest.ts)
  // useRef는 이 화면을 다시 그릴 때도 같은 순서표를 유지해요. .current로 꺼내 써요.
  const labelOrder = useRef(createLatest())

  // 회원 정보의 한 칸이 바뀌었을 때: 이 화면과 App 둘 다, 그 칸만 바꾼다.
  // 예전에는 답에 든 회원 정보 전체로 바꿔서, 늦게 온 닉네임 답이 그사이 바꾼 쓰는 방식(팀)을 예전 값(혼자)으로 되돌렸다 (Codex 3차 4번)
  function patchUser(id: number, fields: UserFields) {
    // prev는 가장 최근의 설정이에요. ...prev로 모든 칸을 복사하고 user만 새로 만들어요.
    // ...prev.user 뒤에 ...fields를 덧붙여 겹친 칸만 바꿔요. 다른 회원의 답이면 그대로 둬요.
    setData((prev) => (prev && prev.user.id === id ? { ...prev, user: { ...prev.user, ...fields } } : prev))
    onMeChange(id, fields)
  }

  // 라벨 목록 답을 받았을 때. 그 뒤에 보낸 요청의 답이 이미 들어왔으면 이 답은 늦게 온 옛 목록이라 버린다 (독립 리뷰 C12).
  // 버린 답이 라벨을 바꾼 요청의 것이면, 먼저 들어온 목록에 그 바뀐 것이 빠졌을 수 있으므로 목록을 한 번 더 받아 온다
  function takeLabels(seq: number, labels: LabelSetting[], fromChange: boolean) {
    // seq가 이미 반영한 번호보다 클 때만 받아들여요. 오래된 변경 결과를 건너뛰었다면
    // 단순 조회로 최신 목록을 한 번 더 물어봐요. 단순 조회가 늦었다고 또 요청하지는 않아요.
    if (labelOrder.current.apply(seq)) {
      setData((prev) => prev && { ...prev, labels })
    } else if (fromChange) {
      reloadLabels()
    }
  }

  // 라벨 목록을 다시 받아 온다 (상황을 바꾸며 기본 라벨이 늘었을 때, 다른 탭에서 라벨이 바뀐 것을 알았을 때).
  // 받아 온 목록을 돌려준다 (라벨 관리가 "지금 값"으로 다시 묻거나 알려 줄 때 쓴다). 못 받으면 null
  // Promise는 기다리면 결과가 나오는 작업이에요. 여기서는 결과가 라벨 목록이거나 null이에요.
  // 설정 전체를 받아도 이곳에서는 라벨만 갱신해요. 다른 저장 작업으로 바뀐 정보는 그대로 남겨요.
  async function reloadLabels(): Promise<LabelSetting[] | null> {
    const seq = labelOrder.current.next()
    const result = await api<SettingsData>('GET', '/api/settings')
    if (result.ok && result.data !== null) {
      takeLabels(seq, result.data.labels, false)
      return result.data.labels
    }
    return null
  }

  // 아래는 JSX예요. {조건 && (...)}는 조건이 맞을 때만 그 안을 그려요. 데이터가 온 뒤에만
  // 자식 화면들을 열어요. 각 자식의 onSaved는 저장에 성공한 자식이 부모에게 알리는 함수예요.
  // GoogleAuth의 purpose="link"는 지금 로그인한 플래너 회원에게 Google 계정을 연결하는 모드예요.
  return (
    <>
      <div className="page-head">
        <div className="page-head-stack">
          <button type="button" autoFocus className="back-link" onClick={onBack}>
            <svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <path d="M19 12H5M11 18l-6-6 6-6"></path>
            </svg>
            {t.backLabel}
          </button>
          <h1>{t.accountTitle}</h1>
        </div>
      </div>


      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">{tr('불러오는 중...')}</p>}

      {data !== null && (
        <div className="settings">
          <NicknameForm user={data.user} onSaved={(user) => patchUser(user.id, { nickname: user.nickname })} />
          <PasswordForm onSaved={onPasswordSaved} />
          <GoogleAuth key={data.user.id} purpose="link" userId={data.user.id} userEmail={data.user.email} />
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
// 여러 폼에서 함께 쓰는 작은 컴포넌트예요. 화면 읽기 프로그램에도 실패는 alert로,
// 저장 성공 같은 일상 안내는 status로 전달해요.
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
  // 서버에 저장된 이름으로 입력을 시작해요. 이후 입력 중인 글은 여기서 따로 보관해요.
  const nickname = useNicknameInput(user.nickname)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  // form의 onSubmit이 불러요. preventDefault()로 브라우저의 기본 페이지 이동을 막고
  // sent에 버튼을 누른 순간의 닉네임을 적어 둬요. busy가 참이면 저장 버튼을 잠가요.
  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    const sent = nickname.read()
    if (sent === null || busy) return
    setBusy(true)
    setError('')
    setStatus('')
    const result = await api<User>('PUT', '/api/settings/nickname', { nickname: sent })
    setBusy(false)
    if (result.ok && result.data !== null) {
      nickname.acceptSaved(sent, result.data.nickname)
      setStatus(tr('닉네임을 바꿨어요.'))
      onSaved(result.data)
    } else {
      setError(result.message)
    }
  }

  // 버튼을 누르거나 Enter로 제출하면 form의 onSubmit이 위 submit 함수를 불러요.
  return (
    <form className="panel" onSubmit={submit} noValidate>
      <h2>{tr('닉네임')}</h2>
      <p className="sub small">{tr('팀원들에게 보이는 이름이에요. 이메일({0})은 바꿀 수 없어요.', user.email)}</p>
      <label>
        {tr('닉네임 (1~20자)')}
        <input type="text" {...nickname.props} />
      </label>
      <Result error={error} status={status} />
      <button type="submit" className="btn-primary" disabled={busy}>
        {tr('닉네임 저장')}
      </button>
    </form>
  )
}

// 비밀번호 바꾸기. 지금 비밀번호를 한 번 더 넣어야 한다
function PasswordForm({ onSaved }: { onSaved: () => void }) {
  // 지금 암호, 새 암호, 확인용 새 암호를 각각 따로 기억해요. 마지막 두 값을 화면에서 비교해요.
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  // '비밀번호 바꾸기'를 누르면 이전 안내를 지우고, 두 새 값이 같을 때만 서버에 확인을 요청해요.
  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    setError('')
    // 새 비밀번호 두 칸이 다르면 서버에 보내지 않는다
    if (next !== confirm) {
      setError(tr('새 비밀번호와 확인이 서로 달라요.'))
      return
    }
    setBusy(true)
    // 서버에 필요한 두 값만 보내요. 확인용 입력은 보내지 않아요. 성공하면 204로 본문이 없어서
    // api<null>을 써요. '로그인 유지' 기기의 인증을 끝내는 처리는 서버의 password 메서드에서 해요.
    const result = await api<null>('PUT', '/api/settings/password', { currentPassword: current, newPassword: next })
    setBusy(false)
    // 성공한 경우에만 세 칸을 비워요. 실패한 경우에는 서버가 돌려준 이유를 보여 줘요.
    if (result.ok) {
      setCurrent('')
      setNext('')
      setConfirm('')
      onSaved()
    } else {
      setError(result.message)
    }
  }

  // type="password"는 화면에서 글자를 가려요. autoComplete로 브라우저에 현재 암호 칸과
  // 새 암호 칸을 구분해 줘요. onChange에서 event.target.value가 방금 입력된 값이에요.
  return (
    <form className="panel" onSubmit={submit} noValidate>
      <h2>{tr('비밀번호')}</h2>
      <label>
        {tr('지금 비밀번호')}
        <input
          type="password"
          value={current}
          autoComplete="current-password"
          onChange={(event) => setCurrent(event.target.value)}
        />
      </label>
      <label>
        {tr('새 비밀번호 (8자 이상, 1234처럼 쉬운 것은 안 돼요)')}
        <input type="password" value={next} autoComplete="new-password" onChange={(event) => setNext(event.target.value)} />
      </label>
      <label>
        {tr('새 비밀번호 확인')}
        <input
          type="password"
          value={confirm}
          autoComplete="new-password"
          onChange={(event) => setConfirm(event.target.value)}
        />
      </label>
      {error && <p className="error" role="alert">{error}</p>}
      <button type="submit" className="btn-primary" disabled={busy}>
        {tr('비밀번호 바꾸기')}
      </button>
    </form>
  )
}

// 내 상황 바꾸기 (+ 새 상황의 기본 라벨 더하기)
// 상황 저장으로 회원 정보와 라벨 목록이 함께 달라질 수 있어요. 바뀐 부분을 알려 줄 함수를 둘로 나눠요.
type SituationFormProps = {
  data: SettingsData
  onSaved: (user: User) => void
  onLabelsAdded: () => void
}

function SituationForm({ data, onSaved, onLabelsAdded }: SituationFormProps) {
  // ??는 왼쪽 값이 없으면 오른쪽을 써요. 상황이 정해지지 않았다면 아직 고르지 않은 빈 글자예요.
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
    // 상황 코드와 '기본 라벨도 더하기' 체크 여부를 보내요. 추가된 개수와 한도 때문에
    // 추가하지 못한 개수를 따로 받으므로 상황을 저장한 뒤 일부만 추가된 경우도 안내할 수 있어요.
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
    // 중괄호 안의 이름 세 개로 결과를 나눠 꺼내요. 예를 들어 addedLabels가 2, skippedForLimit이 1이면
    // 두 개를 더했고 하나는 못 더했다고 알려요. 실제로 늘어난 경우에만 라벨 목록을 다시 받아요.
    const { user, addedLabels, skippedForLimit } = result.data
    onSaved(user)
    let text = tr('상황을 바꿨어요.')
    if (addPresets) {
      text += addedLabels > 0 ? tr(' 기본 라벨 {0}개를 더했어요.', addedLabels) : tr(' 더할 새 라벨은 없었어요.')
      if (skippedForLimit > 0) {
        text += tr(' 라벨이 {0}개라서 {1}개는 못 더했어요.', data.labelLimit, skippedForLimit)
      }
      if (addedLabels > 0) {
        onLabelsAdded()
      }
    }
    setStatus(text)
  }

  // situations.map이 상황마다 하나씩 선택 버튼을 그려요. 같은 name인 radio 중 하나만 골라요.
  // option.code는 서버에 보낼 값이고, 옆 라벨 예시는 실제로 저장하기 전에 미리 보여 줄 목록이에요.
  return (
    <form className="panel" onSubmit={submit} noValidate>
      <fieldset className="plain-fieldset">
        <legend>{tr('내 상황')}</legend>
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
                <span className="choice-name">{trPreset(option.name)}</span>
                <span className="choice-labels">
                  {option.labels.map((label) => {
                    const color = colorOf(label.color)
                    return (
                      <span key={label.name} className="mini-tag" style={{ background: color.bg, color: color.fg }}>
                        {trPreset(label.name)}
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
        {tr('고른 상황의 기본 라벨도 내 라벨에 더하기 (이미 있는 이름은 건너뛰어요)')}
      </label>
      <Result error={error} status={status} />
      <button type="submit" className="btn-primary" disabled={busy}>
        {tr('상황 저장')}
      </button>
    </form>
  )
}

// 쓰는 방식 (혼자 / 팀). 고르면 바로 저장한다
function UseTypeForm({ data, onSaved }: { data: SettingsData; onSaved: (user: User) => void }) {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

  // 혼자/팀 중 하나를 누르면 별도 저장 버튼 없이 바로 요청해요. 성공하면 onSaved로 반영해요.
  // 쓰는 방식을 '혼자'로 바꿔도 팀원 기록은 남아요. 팀 공유 여부를 아래에서 teamName으로 따로 판단해요.
  async function choose(useType: string) {
    setBusy(true)
    setError('')
    setStatus('')
    const result = await api<User>('PUT', '/api/settings/use-type', { useType })
    setBusy(false)
    if (result.ok && result.data !== null) {
      onSaved(result.data)
      setStatus(tr('쓰는 방식을 바꿨어요.'))
    } else {
      setError(result.message)
    }
  }

  return (
    <section className="panel" aria-labelledby="use-type-title">
      <h2 id="use-type-title">{tr('쓰는 방식')}</h2>
      <p className="sub small">{tr('팀에 들어가고 나가는 것은 팀 화면에서 해요. 여기서는 어떻게 쓸지만 적어 둬요.')}</p>
      {/* 지금 내 달력이 팀원에게 보이는지. "혼자 쓰기"를 골라도 팀에서 나가지지는 않으므로 분명히 알려 준다 */}
      <p className="notice-box">
        {data.teamName !== null
          ? tr('지금 \'{0}\' 팀에 들어가 있어서 팀원이 내 라벨과 일정(제목·시간)을 볼 수 있어요. "혼자 쓰기"를 골라도 공유는 멈추지 않아요. 공유를 멈추려면 팀 화면에서 "팀에서 나가기"를 눌러 주세요.', data.teamName)
          : tr('지금은 팀에 들어가 있지 않아서 내 달력은 나만 봐요.')}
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
            {trPreset(option.name)}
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

  // 체크박스의 checked 값은 true 또는 false예요. 회원이 메일을 받고 싶은지(emailNotify)와
  // 서버가 지금 보낼 수 있는지(mailAvailable)는 달라요. 여기에서는 답의 회원 선택만 부모에게 알려요.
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
      setStatus(result.data.emailNotify ? tr('이메일 알림을 켰어요.') : tr('이메일 알림을 껐어요.'))
    } else {
      setError(result.message)
    }
  }

  // checked는 저장된 값을 보여 줘요. 요청이 실패하면 onSaved를 부르지 않으므로 기존 상태가 남아요.
  // 메일 발송이 꺼진 서버에서도 종 알림은 따로 작동해요.
  return (
    <section className="panel" aria-labelledby="email-title">
      <h2 id="email-title">{tr('이메일 알림')}</h2>
      <label className="check">
        <input
          type="checkbox"
          checked={data.emailNotify}
          disabled={busy}
          onChange={(event) => toggle(event.target.checked)}
        />
        {tr('일정 알림을 이메일({0})로도 받기', data.user.email)}
      </label>
      <p className="sub small">
        {tr('켜면 가입한 이메일로 일정 제목과 시간이 가요. 이메일 주소가 정말 내 것인지는 확인하지 않으니, 주소가 맞는지 먼저 확인해 주세요.')}
      </p>
      {!data.mailAvailable && (
        <p className="notice-box">
          {tr('지금은 서버에서 메일을 보내지 않아요. 켜 두면 서버에서 메일 보내기를 시작한 뒤부터 받아요. 화면 오른쪽 위 종 버튼 알림은 그대로 와요.')}
        </p>
      )}
      <Result error={error} status={status} />
    </section>
  )
}

export default SettingsPage
