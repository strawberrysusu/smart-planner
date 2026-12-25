import { useEffect, useRef, useState, type ReactNode } from 'react'
import { api, getCurrentUserId, type Logout, type User } from './api'
import { confirmDialog } from './ui/confirmDialog'
import SettingsReauth from './SettingsReauth'
import { clearSettingsProof, hasSettingsProof } from './settingsProof'
import CalendarPreferences from './CalendarPreferences'
import { colorOf } from './labelColors'
import LabelSettings from './LabelSettings'
import GoogleAuth from './GoogleAuth'
import SocialLoginSettings from './SocialLoginSettings'
import InterviewPage from './InterviewPage'
import { canLeavePage } from './leaveGuard'
import { settingsText } from './settingsI18n'
import { useSettingsPreferences } from './settingsPreferences'
import { useNicknameInput } from './useNicknameInput'
import { prepareVocaLogin } from './vocaLogin'
import { createLatest } from './latest'
import type { LabelList, SettingsData } from './types'
import BackLink from './ui/components/BackLink'
import {
  SETTINGS_GROUP_TITLE,
  SETTINGS_LOGOUT_ROW,
  SETTINGS_ROW,
  SETTINGS_ROW_ICON,
} from './ui/settingsStyles'
import { tr, trPreset } from './i18n'

type UserFields = Partial<Pick<User, 'nickname' | 'situation'>>

type Props = {
  onMeChange: (id: number, fields: UserFields) => void
  onBack: () => void
}

type SettingsMenuProps = Props & {
  beforePasswordChange?: () => boolean
  onBackground?: () => void
  plannerOptions?: ReactNode
  onLogout: Logout
  vocaUrl: string
  variant?: 'page' | 'modal'
  section?: 'menu' | 'account' | 'interview'
  onSectionChange?: (section: 'menu' | 'account' | 'interview') => void
  initialView?: 'menu' | 'account'
}

function SettingsModalShell({
  title,
  subtitle,
  onBack,
  onClose,
  children,
}: {
  title: string
  subtitle?: string
  onBack?: () => void
  onClose: () => void
  children: ReactNode
}) {
  const closeRef = useRef<HTMLButtonElement>(null)
  const onCloseRef = useRef(onClose)
  const onBackRef = useRef(onBack)
  useEffect(() => {
    onCloseRef.current = onClose
    onBackRef.current = onBack
  }, [onClose, onBack])
  useEffect(() => {
    closeRef.current?.focus()
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        event.preventDefault()
        ;(onBackRef.current ?? onCloseRef.current)()
      }
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [])

  const iconButton = 'inline-flex size-8 shrink-0 items-center justify-center rounded-full text-light-on-surface-variant hover:bg-light-surface-container-high dark:text-dark-on-surface-variant dark:hover:bg-dark-surface-container-high'

  return (
    <div
      onClick={onClose}
      className="fixed inset-0 z-50 bg-light-on-surface/40 dark:bg-black/60 flex items-center justify-center p-4 animate-backdrop-enter"
    >
      <div
        onClick={(event) => event.stopPropagation()}
        role="dialog"
        aria-modal="true"
        aria-label={title}
        className="w-full max-w-2xl rounded-lg bg-light-surface dark:bg-dark-surface border border-light-outline-variant dark:border-dark-outline-variant shadow-xl flex flex-col max-h-[90vh] animate-modal-enter"
      >
        <header className="flex items-start gap-3 border-b border-light-outline-variant dark:border-dark-outline-variant px-5 py-4 shrink-0">
          <div className="flex min-w-0 flex-1 flex-col items-start gap-1.5">
            {onBack && <BackLink onClick={onBack} label={tr('뒤로')} />}
            <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface">{title}</h2>
            {subtitle && (
              <p className="mt-0.5 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">{subtitle}</p>
            )}
          </div>
          <button ref={closeRef} type="button" onClick={onClose} aria-label={tr('닫기')} className={`mt-0.5 ${iconButton}`}>
            <span className="material-symbols-outlined text-[18px]" aria-hidden="true">close</span>
          </button>
        </header>
        <div className="settings-dialog min-h-0 flex-1 overflow-y-auto p-4 sm:p-5">{children}</div>
      </div>
    </div>
  )
}

function SettingsPage({ onBackground, plannerOptions, onMeChange, onBack, onLogout, beforePasswordChange, vocaUrl, variant = 'page', initialView = 'menu', section, onSectionChange }: SettingsMenuProps) {
  const direct = initialView === 'account'
  const [localSection, setLocalSection] = useState<'menu' | 'account' | 'interview'>(initialView)
  const [proof, setProof] = useState<'verify' | 'password' | 'expired' | 'verified'>(() => hasSettingsProof() ? 'verified' : 'verify')
  const requested = section ?? localSection
  const view = requested === 'account' && !hasSettingsProof() ? (proof === 'expired' ? 'expired' : 'verify') : requested
  const changeSection = onSectionChange ?? setLocalSection
  const [passwordChanged, setPasswordChanged] = useState(false)
  const accountButton = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    function expire() {
      setProof('expired')
    }
    window.addEventListener('settings-proof-expired', expire)
    return () => window.removeEventListener('settings-proof-expired', expire)
  }, [])

  function openAccount() {
    setPasswordChanged(false)
    setProof(hasSettingsProof() ? 'verified' : 'verify')
    changeSection('account')
  }

  function passwordSaved() {
    clearSettingsProof()
    setProof('verify')
    setPasswordChanged(true)
    changeSection('menu')
  }
  const backToSettings = () => changeSection('menu')
  const { preferences } = useSettingsPreferences()
  const t = settingsText(preferences.language)
  const inModal = variant === 'modal'

  const notice = passwordChanged && (
    <p className="notice-box" role="status">{tr('비밀번호를 바꿨어요. 다음 로그인부터 새 비밀번호를 쓰세요.')}</p>
  )
  const verification = (view === 'verify' || view === 'expired') && (
    <SettingsReauth
      expired={view === 'expired'}
      passwordOnly={proof === 'password'}
      onSuccess={() => setProof('verified')}
      onCancel={() => {
        if (direct) return onBack()
        setProof('verify')
        backToSettings()
        accountButton.current?.focus()
      }}
    />
  )
  if (direct && verification) return verification
  if (direct && passwordChanged) {
    return <SettingsModalShell title={t.accountTitle} onClose={onBack}>{notice}</SettingsModalShell>
  }
  if (view === 'account') {
    const account = <AccountSettings onMeChange={onMeChange} onBack={backToSettings} embedded={inModal}
      onPasswordSaved={passwordSaved} onLogout={onLogout} beforePasswordChange={beforePasswordChange}
      onRecheck={() => { clearSettingsProof(); setProof('password') }} />
    const canGoBackToMenu = initialView === 'menu'
    return inModal
      ? <SettingsModalShell title={t.accountTitle} onBack={canGoBackToMenu ? backToSettings : undefined} onClose={onBack}>{account}</SettingsModalShell>
      : account
  }
  if (view === 'interview') {
    const leaveInterview = () => {
      const result = canLeavePage()
      if (result === true) backToSettings()
      else if (typeof result !== 'boolean') void result.then((ok) => { if (ok) backToSettings() })
    }
    const closeSettings = () => {
      const result = canLeavePage()
      if (result === true) onBack()
      else if (typeof result !== 'boolean') void result.then((ok) => { if (ok) onBack() })
    }
    const interview = <InterviewPage onBack={backToSettings} backLabel={t.backLabel} embedded={inModal} />
    return inModal
      ? <SettingsModalShell title={t.interview} onBack={leaveInterview} onClose={closeSettings}>{interview}</SettingsModalShell>
      : interview
  }

  const menu = (
    <section
      className="settings-menu flex w-full flex-col gap-3"
      aria-labelledby={inModal ? undefined : 'settings-title'}
      aria-label={inModal ? t.title : undefined}
    >
      {!inModal && (
        <header className="settings-hero">
          <BackLink onClick={onBack} label={t.backLabel} autoFocus={!passwordChanged} />
          <p className="settings-eyebrow">{t.eyebrow}</p>
          <h1 id="settings-title">{t.title}</h1>
          <p className="settings-lead">{t.lead}</p>
        </header>
      )}

      <CalendarPreferences onBackground={onBackground}>{plannerOptions}</CalendarPreferences>

      <LabelSettingsSection />

      <h2 id="account-title" className={SETTINGS_GROUP_TITLE}>
        {t.accountGroup}
      </h2>
      {notice}
      <button ref={accountButton} type="button" className={SETTINGS_ROW} autoFocus={passwordChanged} onClick={openAccount}>
        <span className={SETTINGS_ROW_ICON} aria-hidden="true">manage_accounts</span>
        <span className="flex min-w-0 flex-col">
          <span className="font-body text-body-md font-medium">{t.accountTitle}</span>
          <small className="mt-0.5 font-body text-body-sm font-normal text-light-on-surface-variant dark:text-dark-on-surface-variant">
            {t.accountHint}
          </small>
        </span>
        <span className={`${SETTINGS_ROW_ICON} ml-auto`} aria-hidden="true">chevron_right</span>
      </button>

      {verification}
      <h2 id="learning-title" className={SETTINGS_GROUP_TITLE}>
        {t.learningGroup}
      </h2>
      <nav aria-labelledby="learning-title" className="flex flex-col gap-2">
        <button type="button" className={SETTINGS_ROW} onClick={() => changeSection('interview')}>
          <span className={SETTINGS_ROW_ICON} aria-hidden="true">record_voice_over</span>
          <span className="min-w-0 font-body text-body-md font-medium">{t.interview}</span>
          <span className={`${SETTINGS_ROW_ICON} ml-auto`} aria-hidden="true">chevron_right</span>
        </button>
        {vocaUrl && (
          <a className={SETTINGS_ROW} href={vocaUrl} onClick={prepareVocaLogin} onAuxClick={prepareVocaLogin} target="_blank" rel="noopener noreferrer" title={t.openInNewTab}>
            <span className={SETTINGS_ROW_ICON} aria-hidden="true">menu_book</span>
            <span className="min-w-0 font-body text-body-md font-medium">{t.vocabulary}</span>
            <span className={`${SETTINGS_ROW_ICON} ml-auto`} aria-hidden="true">open_in_new</span>
          </a>
        )}
        <a className={SETTINGS_ROW} href="/java-practice.html" target="_blank" rel="noopener noreferrer" title={t.openInNewTab}>
          <span className={SETTINGS_ROW_ICON} aria-hidden="true">code</span>
          <span className="min-w-0 font-body text-body-md font-medium">{t.java}</span>
          <span className={`${SETTINGS_ROW_ICON} ml-auto`} aria-hidden="true">open_in_new</span>
        </a>
      </nav>

      <button type="button" className={SETTINGS_LOGOUT_ROW} onClick={() => onLogout()}>
        <span className="material-symbols-outlined shrink-0 text-[20px]" aria-hidden="true">logout</span>
        <span className="min-w-0 font-body text-body-md font-medium">{t.logout}</span>
      </button>
    </section>
  )

  return inModal
    ? <SettingsModalShell title={t.title} subtitle={t.lead} onClose={onBack}>{menu}</SettingsModalShell>
    : menu
}

function LabelSettingsSection() {
  const [data, setData] = useState<LabelList | null>(null)
  const [error, setError] = useState('')
  const order = useRef(createLatest())
  const mounted = useRef(true)

  useEffect(() => {
    mounted.current = true
    const seq = order.current.next()
    void api<LabelList>('GET', '/api/labels').then((result) => {
      if (!mounted.current) return
      if (result.ok && result.data !== null) {
        if (order.current.apply(seq)) {
          setData(result.data)
          setError('')
        }
      } else {
        setError(result.message)
      }
    })
    return () => { mounted.current = false }
  }, [])

  async function reload(): Promise<LabelList | null> {
    const seq = order.current.next()
    const result = await api<LabelList>('GET', '/api/labels')
    if (!mounted.current) return null
    if (result.ok && result.data !== null) {
      if (order.current.apply(seq)) {
        setData(result.data)
        setError('')
      }
      return result.data
    }
    setError(result.message)
    return null
  }

  function take(seq: number, list: LabelList, fromChange: boolean) {
    if (order.current.apply(seq)) {
      setData(list)
      setError('')
    } else if (fromChange) {
      void reload()
    }
  }

  return (
    <div className="settings settings-form">
      {error !== '' && <p className="error" role="alert">{error}</p>}
      {data !== null ? (
        <LabelSettings
          labels={data.labels}
          other={data.other}
          limit={data.limit}
          nameMax={data.nameMax}
          nextSeq={() => order.current.next()}
          onChange={(seq, list) => take(seq, list, true)}
          onStale={async () => (await reload())?.labels ?? null}
        />
      ) : error === '' && (
        <p className="settings-loading" role="status">
          {tr('불러오는 중...')}
        </p>
      )}
    </div>
  )
}

function AccountSettings({ onMeChange, onBack, onPasswordSaved, onLogout, beforePasswordChange, onRecheck, embedded = false }: Props & {
  beforePasswordChange?: () => boolean
  embedded?: boolean; onPasswordSaved: () => void; onLogout: Logout; onRecheck: () => void
}) {
  const { preferences } = useSettingsPreferences()
  const t = settingsText(preferences.language)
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

  function patchUser(id: number, fields: UserFields) {
    setData((prev) => (prev && prev.user.id === id ? { ...prev, user: { ...prev.user, ...fields } } : prev))
    onMeChange(id, fields)
  }

  return (
    <div className="settings-account">
      {!embedded && (
        <header className="settings-hero">
          <BackLink onClick={onBack} label={t.backLabel} autoFocus />
          <p className="settings-eyebrow">{t.accountGroup}</p>
          <h1>{t.accountTitle}</h1>
          <p className="settings-lead">{t.accountLead}</p>
        </header>
      )}

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && (
        <p className="settings-loading" role="status">
          {tr('불러오는 중...')}
        </p>
      )}

      {data !== null && (
        <div className="settings settings-form">
          <NicknameForm user={data.user} onSaved={(user) => patchUser(user.id, { nickname: user.nickname })} />
          <PasswordForm beforeChange={beforePasswordChange} onSaved={onPasswordSaved} onSignedOut={() => void onLogout('password')} />
          <LogoutAll userId={data.user.id} onLogout={onLogout} />
          <SocialLoginSettings user={data.user} socialLogins={data.socialLogins} onLogout={onLogout} onRecheck={onRecheck} />
          <GoogleAuth key={data.user.id} purpose="link" userId={data.user.id} userEmail={data.user.email} />
          <SituationForm
            data={data}
            onSaved={(user) => patchUser(user.id, { situation: user.situation })}
          />
          <EmailForm data={data} onSaved={(on) => setData((prev) => prev && { ...prev, emailNotify: on })} />
          <AccountDeletion user={data.user} onLogout={onLogout} />
        </div>
      )}
    </div>
  )
}

function AccountDeletion({ user, onLogout }: { user: User; onLogout: Logout }) {
  const [acknowledged, setAcknowledged] = useState(false)
  const [busy, setBusy] = useState(false)
  const dialog = useRef<AbortController | null>(null)
  useEffect(() => () => dialog.current?.abort(), [])

  async function confirmDeletion() {
    if (!acknowledged || busy) return
    dialog.current = new AbortController()
    setBusy(true)
    try {
      const confirmed = await confirmDialog({
        signal: dialog.current.signal,
        title: tr('회원 탈퇴를 신청할까요?'),
        message: user.email + '\n\n' + tr('15일이 지나면 계정과 개인 자료를 복구할 수 없어요. 저장하지 않은 내용은 사라질 수 있어요.'),
        cancelLabel: tr('계정 유지'),
        confirmLabel: tr('탈퇴 신청'),
        danger: true,
      })
      if (confirmed && !dialog.current.signal.aborted && getCurrentUserId() === user.id && hasSettingsProof()) {
        await onLogout('delete')
      }
    } finally {
      dialog.current = null
      setAcknowledged(false)
      setBusy(false)
    }
  }

  return (
    <section className="panel account-deletion" aria-labelledby="account-deletion-title">
      <h2 id="account-deletion-title">{tr('회원 탈퇴')}</h2>
      <p className="sub small">{tr('신청 즉시 모든 기기에서 로그아웃돼요. 15일 안에 다시 로그인해 탈퇴를 취소하면 일정과 할 일을 되찾을 수 있어요.')}</p>
      <ul className="sub small flex flex-col gap-2 list-disc pl-5">
        <li>{tr('모든 팀에서 바로 나가며, 마지막 팀원이면 팀도 삭제돼요. 계정을 복구해도 팀 소속과 약속 초대는 돌아오지 않아요.')}</li>
        <li>{tr('일정·메모·할 일 목록·목표는 공유가 해제돼요.')}</li>
        <li>{tr('다른 계정과의 연동은 해제돼요.')}</li>
      </ul>
      <label className="check">
        <input type="checkbox" checked={acknowledged} disabled={busy} onChange={event => setAcknowledged(event.target.checked)} />
        {tr('팀과 초대에 미치는 영향을 확인했어요.')}
      </label>
      <button type="button" className="btn-secondary" disabled={!acknowledged || busy} onClick={confirmDeletion}>
        {tr('탈퇴 신청')}
      </button>
    </section>
  )
}

function LogoutAll({ userId, onLogout }: { userId: number; onLogout: Logout }) {
  const [busy, setBusy] = useState(false)

  async function confirmLogout() {
    if (busy) return
    setBusy(true)
    try {
      const confirmed = await confirmDialog({
        title: tr('모든 기기에서 로그아웃할까요?'),
        message: tr('이 기기도 로그아웃돼요. 다른 기기는 다음 요청부터 다시 로그인해야 해요. 저장하지 않은 내용은 사라질 수 있어요.'),
        confirmLabel: tr('모든 기기에서 로그아웃'),
        danger: true,
      })
      if (confirmed && getCurrentUserId() === userId && hasSettingsProof()) await onLogout('all')
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="panel">
      <h2>{tr('로그인 관리')}</h2>
      <p className="sub small">{tr('공용 PC나 분실한 기기에 남아 있는 로그인도 함께 종료해요.')}</p>
      <button type="button" className="btn-secondary" disabled={busy} onClick={confirmLogout}>
        {tr('모든 기기에서 로그아웃')}
      </button>
    </section>
  )
}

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

function NicknameForm({ user, onSaved }: { user: User; onSaved: (user: User) => void }) {
  const nickname = useNicknameInput(user.nickname)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')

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

function PasswordForm({ beforeChange, onSaved, onSignedOut }: {
  beforeChange?: () => boolean; onSaved: () => void; onSignedOut: () => void
}) {
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    setError('')
    if (next !== confirm) {
      setError(tr('새 비밀번호와 확인이 서로 달라요.'))
      return
    }
    if (busy || beforeChange?.() === false) return
    setBusy(true)
    const result = await api<null>('PUT', '/api/settings/password', { currentPassword: current, newPassword: next })
    setBusy(false)
    if (result.ok) {
      setCurrent('')
      setNext('')
      setConfirm('')
      if (result.sessionEnded) onSignedOut()
      else onSaved()
    } else {
      setError(result.message)
    }
  }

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

type SituationFormProps = {
  data: SettingsData
  onSaved: (user: User) => void
}

function SituationForm({ data, onSaved }: SituationFormProps) {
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
    let text = tr('상황을 바꿨어요.')
    if (addPresets) {
      text += addedLabels > 0 ? tr(' 기본 라벨 {0}개를 더했어요.', addedLabels) : tr(' 더할 새 라벨은 없었어요.')
      if (skippedForLimit > 0) {
        text += tr(' 라벨이 {0}개라서 {1}개는 못 더했어요.', data.labelLimit, skippedForLimit)
      }
    }
    setStatus(text)
  }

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
      setStatus(result.data.emailNotify ? tr('이메일 알림을 켰어요.') : tr('이메일 알림을 껐어요.'))
    } else {
      setError(result.message)
    }
  }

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
        {tr('켜면 가입한 이메일로 일정 제목과 시간이 가요.')}
      </p>
      {!data.mailAvailable && (
        <p className="notice-box">
          {tr('지금은 서버에서 메일을 보내지 않아요. 켜 두면 서버에서 메일 보내기를 시작한 뒤부터 받아요. 종 모양 버튼의 알림은 그대로 와요.')}
        </p>
      )}
      <Result error={error} status={status} />
    </section>
  )
}

export default SettingsPage
