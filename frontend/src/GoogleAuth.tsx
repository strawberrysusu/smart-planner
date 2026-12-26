import { currentLanguage, tr, trServer } from './i18n'
import { useCallback, useEffect, useLayoutEffect, useRef, useState, type SubmitEvent } from 'react'
import AuthPolicies from './AuthPolicies'
import { getCurrentUserId, googleChoose, googleConfig, googleConfirm, googleConnect, googleLink, googleLinkConfirm,
  googleLogin, googleNonce, googleSignup, googleStatus,
  type ApiResult, type GoogleAccountChoice, type RecoveryChallenge, type User } from './api'
import { loadGoogleIdentity, renderGooglePopup } from './googleIdentity'
import { GoogleLoginHelp, GoogleLoginSlot, UnavailableGoogleLogin } from './GoogleLoginEntry'
import { GooglePairButton } from './ui/components/ScheduleAccountHelp'

export type GoogleLoginState = 'idle' | 'sending' | 'confirm' | 'confirming'
type Props = {
  purpose: 'login'
  rememberMe: boolean
  onLoggedIn: (user: User) => void
  onRecovery: (challenge: RecoveryChallenge) => void
  onResetPassword: (email: string) => void
  onLoginState: (state: GoogleLoginState, focus?: 'email') => boolean
} | { purpose: 'link'; userId: number; userEmail: string }
type Stage = GoogleLoginState | 'preparing' | 'ready' | 'error' | 'conflict' | 'linked'
type Challenge = NonNullable<ApiResult<User>['challenge']> & { seq: number; connecting?: boolean }
const nonceLifetime = 5 * 60_000
const googleUnavailable = 'Google 로그인에 연결하지 못했어요. 잠시 후 다시 시도해 주세요.'
const linkConflict = '이미 연결된 계정이 있거나 사용 중인 Google 주소예요.'
const invalidEmail = '기존 펜타스크 이메일을 올바르게 입력해 주세요.'

function GoogleEmail({ email }: { email: string }) {
  return <span style={{ display: 'block', overflowWrap: 'anywhere' }}>
    <span className="sub small">{tr('선택한 Google 이메일')}</span><br />
    <strong><bdi>{email}</bdi></strong>
  </span>
}

function loggedInUser(result: ApiResult<User | null>) {
  const user = result.data
  return result.ok && result.status === 200 && user && Number.isSafeInteger(user.id)
    && typeof user.email === 'string' && typeof user.nickname === 'string' ? user : null
}

export default function GoogleAuth(props: Props) {
  const language = currentLanguage()
  const [clientId, setClientId] = useState<string | null>(null)
  const [configError, setConfigError] = useState('')
  const [reload, setReload] = useState(0)
  const [stage, setStage] = useState<Stage>('idle')
  const [error, setError] = useState('')
  const [challenge, setChallenge] = useState<Challenge | null>(null)
  const email = useRef<HTMLInputElement>(null)
  const password = useRef<HTMLInputElement>(null)
  const submitting = useRef(false)
  const section = useRef<HTMLElement>(null)
  const host = useRef<HTMLDivElement>(null)
  const [prepared, setPrepared] = useState<{ seq: number; deadline: number; fit: () => void } | null>(null)
  const generation = useRef(0)
  const latest = useRef(props)
  const expectedId = props.purpose === 'link' ? props.userId : null
  useLayoutEffect(() => { latest.current = props })
  useLayoutEffect(() => () => { generation.current++ }, [expectedId])
  useLayoutEffect(() => {
    if (stage !== 'confirm') return
    if (email.current && !email.current.value) email.current.focus()
    else (password.current ?? section.current)?.focus()
  }, [stage, challenge])

  useEffect(() => {
    let active = true
    async function load() {
      const result = await googleConfig()
      if (!active || getCurrentUserId() !== expectedId) return
      if (!result.ok || typeof result.data?.enabled !== 'boolean') {
        setConfigError(expectedId === null ? googleUnavailable : result.message || tr('연결 설정을 확인하지 못했어요.'))
        return
      }
      const id = result.data.enabled && typeof result.data.clientId === 'string' ? result.data.clientId.trim() : ''
      if (result.data.enabled && !id) {
        setConfigError('Google 로그인 설정을 확인하지 못했어요.')
        return
      }
      if (id && expectedId !== null) {
        const status = await googleStatus()
        if (!active || getCurrentUserId() !== expectedId) return
        if (!status.ok || typeof status.data?.linked !== 'boolean') {
          setConfigError(status.message || tr('Google 연결 상태를 확인하지 못했어요.'))
          return
        }
        if (status.data.linked) setStage('linked')
      }
      setClientId(id)
    }
    void load()
    return () => { active = false }
  }, [expectedId, reload])

  const start = useCallback(async () => {
    if (!clientId || !host.current || submitting.current || getCurrentUserId() !== expectedId) return
    const seq = ++generation.current
    const current = () => generation.current === seq && getCurrentUserId() === expectedId
    host.current.replaceChildren()
    setError('')
    setStage('preparing')
    function fail(message: string, next: 'error' | 'conflict' = 'error') {
      if (!current()) return
      generation.current++
      host.current?.replaceChildren()
      setError(message)
      setStage(next)
    }
    async function accept(credential: string, preparedNonce: string, deadline: number) {
      if (!current() || submitting.current) return
      if (!credential) return fail(tr('Google 계정 확인을 마치지 못했어요. 다시 시도해 주세요.'))
      const context = latest.current
      if (context.purpose === 'login') {
        if (Date.now() >= deadline) return fail(tr('Google 인증 시간이 지났어요. 다시 시도해 주세요.'))
        if (!context.onLoginState('sending')) return
      }
      submitting.current = true
      setStage('sending')
      host.current?.replaceChildren()
      if (context.purpose === 'login') {
        const result = await googleLogin(credential, context.rememberMe, preparedNonce)
        if (!current()) return
        submitting.current = false
        if (result.recovery) {
          generation.current++
          context.onRecovery(result.recovery)
          return
        }
        if (result.challenge) {
          setChallenge({ ...result.challenge, seq: ++generation.current })
          setStage('confirm')
          context.onLoginState('confirm')
          return
        }
        context.onLoginState('idle')
        const user = loggedInUser(result)
        if (user) context.onLoggedIn(user)
        else fail(result.code === 'GOOGLE_LINK_REQUIRED' || result.code === 'GOOGLE_SIGNUP_REQUIRED' || result.code === 'GOOGLE_ACCOUNT_CHOICE'
          ? tr('Google 인증을 다시 시작해 주세요.') : result.message || tr('Google 로그인에 실패했어요.'))
      } else {
        const result = await googleLink(credential)
        if (!current()) return
        submitting.current = false
        if (result.ok && result.status === 204) setStage('linked')
        else if (result.status === 409 && result.code === 'GOOGLE_DIFFERENT_EMAIL' && result.challenge && 'linkTicket' in result.challenge) {
          setChallenge({ ...result.challenge, seq: ++generation.current })
          setStage('confirm')
        } else if (result.status === 409 && result.code === 'GOOGLE_LINK_CONFLICT') {
          fail(tr(linkConflict), 'conflict')
        } else fail(result.code === 'GOOGLE_DIFFERENT_EMAIL' ? tr('Google 인증을 다시 시작해 주세요.')
          : result.message || tr('Google 계정을 연결하지 못했어요.'))
      }
    }
    try {
      const sdk = await loadGoogleIdentity()
      if (!current()) return
      const deadline = Date.now() + nonceLifetime
      const result = await googleNonce(props.purpose)
      if (!current() || !host.current) return
      const nonce = result.data?.nonce
      if (!result.ok || typeof nonce !== 'string' || !nonce.trim() || Date.now() >= deadline) {
        return fail(expectedId === null && (result.status === 0 || result.status >= 500)
          ? googleUnavailable : result.serverText || result.message || '인증을 준비하지 못했어요. 다시 시도해 주세요.')
      }
      const fit = renderGooglePopup(sdk, host.current, clientId, nonce, credential => accept(credential, nonce, deadline))
      if (props.purpose === 'login') setPrepared({ seq, deadline, fit })
      setStage('ready')
    } catch (err) {
      fail(err instanceof Error ? err.message : 'Google 버튼을 준비하지 못했어요. 다시 시도해 주세요.')
    }
  }, [clientId, expectedId, props.purpose])

  useEffect(() => {
    if (expectedId !== null || !clientId || stage !== 'idle') return
    let active = true
    queueMicrotask(() => { if (active) void start() })
    return () => { active = false }
  }, [expectedId, clientId, stage, start])

  useEffect(() => {
    if (expectedId !== null || stage !== 'ready' || !prepared) return
    const { seq, deadline, fit } = prepared
    const current = () => generation.current === seq && !submitting.current && getCurrentUserId() === null
    function refreshExpired() {
      if (!current() || document.hidden || Date.now() < deadline) return
      generation.current++
      host.current?.replaceChildren()
      setStage('idle')
    }
    const timer = setTimeout(refreshExpired, Math.max(0, deadline - Date.now()))
    // 너비나 언어가 바뀌면 Google 버튼만 다시 그리고 기존 인증 요청은 유지한다.
    let resizeTimer: ReturnType<typeof setTimeout>
    function fitButton() {
      if (!current()) return
      try { fit() } catch {
        generation.current++
        setError('Google 버튼을 준비하지 못했어요. 다시 시도해 주세요.')
        setStage('error')
      }
    }
    fitButton()
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(() => {
      clearTimeout(resizeTimer)
      resizeTimer = setTimeout(fitButton, 150)
    })
    if (host.current) observer?.observe(host.current)
    const renderCheck = setTimeout(() => {
      if (!current() || host.current?.childElementCount) return
      generation.current++
      setError('Google 버튼이 표시되지 않아요. 브라우저 차단 설정을 확인하거나 이메일로 로그인해 주세요.')
      setStage('error')
    }, 10_000)
    document.addEventListener('visibilitychange', refreshExpired)
    window.addEventListener('pageshow', refreshExpired)
    return () => {
      clearTimeout(timer)
      clearTimeout(renderCheck)
      observer?.disconnect()
      clearTimeout(resizeTimer)
      document.removeEventListener('visibilitychange', refreshExpired)
      window.removeEventListener('pageshow', refreshExpired)
    }
  }, [expectedId, stage, prepared, language])

  function endConfirmation(message = '', focus?: 'email') {
    if (submitting.current || challenge?.seq !== generation.current) return
    generation.current++
    if (email.current) email.current.value = ''
    if (password.current) password.current.value = ''
    setChallenge(null)
    setError(message)
    setStage(message ? 'error' : 'idle')
    if (props.purpose === 'login') props.onLoginState('idle', focus)
    if (!focus) section.current?.focus()
  }

  function startConnect() {
    if (!challenge || !('signupTicket' in challenge) || challenge.seq !== generation.current
      || submitting.current || getCurrentUserId() !== null) return
    setChallenge({ ...challenge, connecting: true, seq: ++generation.current })
  }

  function confirm(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault()
    const input = password.current
    const account = email.current
    if (!challenge || challenge.seq !== generation.current || !input || submitting.current) return
    if (account && (!account.value.trim() || account.validity.typeMismatch)) {
      setError(tr(invalidEmail))
      account.focus()
      return
    }
    if (!input.value) {
      setError(tr('기존 펜타스크 비밀번호를 입력해 주세요.'))
      input.focus()
      return
    }
    if ('linkTicket' in challenge) {
      void submitChallenge(() => props.purpose === 'link'
        ? googleLinkConfirm(challenge.linkTicket, input.value)
        : googleConfirm(challenge.linkTicket, input.value, props.rememberMe))
    } else if (props.purpose === 'login' && 'signupTicket' in challenge && challenge.connecting && account) {
      void submitChallenge(() => googleConnect(challenge.signupTicket, account.value.trim(), input.value, props.rememberMe))
    }
    input.value = ''
  }

  function chooseAccount(account: GoogleAccountChoice) {
    if (props.purpose !== 'login' || !challenge || !('choiceTicket' in challenge)) return
    void submitChallenge(() => googleChoose(challenge.choiceTicket, account, props.rememberMe))
  }

  function signup() {
    if (props.purpose !== 'login' || !challenge || !('signupTicket' in challenge)) return
    void submitChallenge(() => googleSignup(challenge.signupTicket, props.rememberMe))
  }

  async function submitChallenge(send: () => Promise<ApiResult<User | null>>) {
    if (submitting.current || challenge?.seq !== generation.current || getCurrentUserId() !== expectedId) return
    submitting.current = true
    setError('')
    setStage('confirming')
    if (props.purpose === 'login') props.onLoginState('confirming')
    const result = await send()
    if (challenge.seq !== generation.current || getCurrentUserId() !== expectedId) return
    submitting.current = false
    const user = loggedInUser(result)
    if (props.purpose === 'link' && result.ok && result.status === 204) {
      endConfirmation()
      setStage('linked')
    } else if (props.purpose === 'login' && user) {
      endConfirmation()
      setStage('sending')
      props.onLoggedIn(user)
    } else if ('choiceTicket' in challenge) {
      endConfirmation(tr('선택한 계정으로 로그인하지 못했어요. Google 인증을 다시 시작해 주세요.'))
    } else if ('signupTicket' in challenge && !challenge.connecting) {
      const reason = result.code === 'GOOGLE_SIGNUP_EXPIRED' ? tr('가입 확인 시간이 지났어요.')
        : result.code === 'GOOGLE_SIGNUP_CONFLICT' ? tr('이미 가입된 계정이 있어요.')
        : result.status === 429 ? tr('시도가 너무 많아요. 잠시 후에') : tr('가입 결과를 확인하지 못했어요.')
      endConfirmation(tr('{0} Google 인증을 다시 시작해 주세요.', reason))
    } else if (result.status === 401 && result.code === 'GOOGLE_PASSWORD_INVALID') {
      setError(challenge.connecting ? tr('기존 펜타스크 이메일과 비밀번호를 다시 확인해 주세요.')
        : tr('비밀번호가 올바르지 않아요. 기존 펜타스크 비밀번호를 다시 입력해 주세요.'))
      setStage('confirm')
      if (props.purpose === 'login') props.onLoginState('confirm')
    } else {
      const reason = result.code === 'GOOGLE_LINK_EXPIRED' || result.code === 'GOOGLE_SIGNUP_EXPIRED' ? tr('연결 확인 시간이 지났어요.')
        : result.status === 429 ? tr('시도가 너무 많아요. 잠시 후에') : tr('연결을 완료하지 못했어요.')
      if (props.purpose === 'link' && result.code === 'GOOGLE_LINK_CONFLICT') {
        endConfirmation(tr(linkConflict))
        setStage('conflict')
      } else if (result.code === 'GOOGLE_LINK_CONFLICT' && result.message) {
        // 다시 인증해도 결과가 같으므로 이유를 그대로 보여 준다.
        endConfirmation(result.message)
      } else endConfirmation(tr('{0} Google 인증을 다시 시작해 주세요.', reason))
    }
  }

  const link = props.purpose === 'link'
  const canRetry = stage === 'error' || stage === 'conflict'
  if (configError) {
    const retry = <button type="button" className="btn-secondary" onClick={() => { setConfigError(''); setClientId(null); setReload(n => n + 1) }}>{link ? tr('연결 상태 다시 확인') : tr('로그인 옵션 다시 확인')}</button>
    return link ? <div className="google-auth"><p className="error" role="alert">{trServer(configError)}</p>{retry}</div>
      : <UnavailableGoogleLogin hint={trServer(configError)} error retry={retry} />
  }
  if (clientId === null) return link ? null : <UnavailableGoogleLogin hint={tr('Google 로그인 사용 여부를 확인하고 있어요.')} />
  if (!clientId) return null
  if (challenge) {
    const sending = stage === 'confirming'
    if ('choiceTicket' in challenge) {
      return (
        <section ref={section} tabIndex={-1} className="google-auth" aria-label={tr('Google 로그인')} aria-describedby="google-choice-help">
          <p id="google-choice-help">{tr('연동된 두 계정 중 로그인할 계정을 선택해 주세요. 일정과 팀은 계정마다 달라요.')}</p>
          <div style={{ display: 'grid', gap: 16 }}>
            <div style={{ display: 'grid', gap: 6 }}>
              <strong id="google-alternate-email" style={{ overflowWrap: 'anywhere' }}><bdi>{challenge.alternateEmail}</bdi></strong>
              <button type="button" aria-describedby="google-alternate-email" disabled={sending} onClick={() => chooseAccount('alternate')}>{tr('기존 아이디로 로그인')}</button>
            </div>
            <div style={{ display: 'grid', gap: 6 }}>
              <strong id="google-primary-email" style={{ overflowWrap: 'anywhere' }}><bdi>{challenge.email}</bdi></strong>
              <button type="button" className="btn-secondary" aria-describedby="google-primary-email" disabled={sending} onClick={() => chooseAccount('primary')}>{tr('Google 가입 계정으로 로그인')}</button>
            </div>
            <button type="button" className="btn-secondary" disabled={sending} onClick={() => endConfirmation()}>{tr('취소')}</button>
          </div>
          {sending && <p role="status">{tr('선택한 계정으로 로그인하고 있어요.')}</p>}
        </section>
      )
    }
    if ('signupTicket' in challenge && !challenge.connecting) {
      return (
        <section ref={section} tabIndex={-1} className="google-auth" aria-label={tr('Google 로그인')} aria-describedby="google-signup-help">
          <p id="google-signup-help">
            <GoogleEmail email={challenge.email} />
            {tr('이 이메일로 가입된 펜타스크 계정이 없어요. 새 계정에는 기존 일정과 팀이 표시되지 않아요.')}
          </p>
          {sending && <p role="status">{tr('새 계정을 만들고 있어요.')}</p>}
          <div style={{ display: 'grid', gap: 12 }}>
            <button type="button" disabled={sending} onClick={startConnect}>{tr('기존 아이디에 Google 연결')}</button>
            <button type="button" className="btn-secondary" disabled={sending} onClick={() => endConfirmation('', 'email')}>{tr('기존 이메일로 로그인')}</button>
            <button type="button" className="btn-secondary" disabled={sending} onClick={() => endConfirmation()}>{tr('다른 Google 계정 선택')}</button>
            <AuthPolicies />
            <button type="button" className="btn-secondary" disabled={sending} onClick={signup}>{tr('새 계정 만들기')}</button>
          </div>
        </section>
      )
    }
    const describedBy = error ? 'google-confirm-help google-confirm-error' : 'google-confirm-help'
    return (
      <section ref={section} tabIndex={-1} className={link ? 'panel google-auth' : 'google-auth'} aria-label={link ? tr('Google 계정 연결') : tr('Google 로그인')}>
        {link && <h2>{tr('Google 계정 연결')}</h2>}
        <p id="google-confirm-help">
          <GoogleEmail email={challenge.email} />
          {link ? tr('현재 로그인한 펜타스크 계정과 이메일이 달라요. 연결하려면 본인 확인이 필요해요.')
            : challenge.connecting ? tr('기존 일정과 팀이 있는 펜타스크 계정의 이메일을 입력해 주세요.')
            : tr('Google에서 확인한 이메일로 가입된 펜타스크 계정이 있어요.')}
          <br />
          {tr('네이버나 Google 비밀번호가 아닌 기존 펜타스크 비밀번호를 입력해 주세요.')}
        </p>
        <form onSubmit={confirm} noValidate style={link ? { display: 'flex', flexDirection: 'column', gap: 12 } : undefined}>
          {challenge.connecting && <label>
            {tr('기존 펜타스크 이메일')}
            <input type="email" ref={email} autoComplete="username" required disabled={sending}
              style={{ minWidth: 0, fontSize: '1rem' }} aria-invalid={error === tr(invalidEmail)} aria-describedby={describedBy} />
          </label>}
          <label>
            {link || challenge.connecting ? tr('기존 펜타스크 비밀번호') : tr('기존 비밀번호')}
            <input type="password" ref={password} autoComplete="current-password" required disabled={sending}
              style={{ minWidth: 0, fontSize: '1rem' }} aria-invalid={!!error && error !== tr(invalidEmail)} aria-describedby={describedBy} />
          </label>
          {error && <p id="google-confirm-error" className="error" role="alert">{trServer(error)}</p>}
          {sending && <p role="status">{tr('비밀번호를 확인하고 있어요.')}</p>}
          <button type="submit" className="btn-primary" disabled={sending}>{link ? tr('Google 연결 완료') : tr('연결하고 로그인')}</button>
          <button type="button" className="btn-secondary" disabled={sending} onClick={() => endConfirmation()}>{tr('취소')}</button>
        </form>
        {props.purpose === 'login' ? <>
          <p className="sub small">{tr('카카오·네이버로 가입해 펜타스크 비밀번호가 없다면 비밀번호 찾기에서 먼저 설정한 뒤 Google 로그인을 다시 시도해 주세요.')}</p>
          <button type="button" className="auth-recover" disabled={sending} onClick={() => {
            if (submitting.current || challenge.seq !== generation.current || getCurrentUserId() !== null) return
            const address = challenge.connecting ? email.current?.value.trim() ?? '' : challenge.email
            endConfirmation()
            props.onResetPassword(address)
          }}>{tr('비밀번호 찾기')}</button>
        </> : <p className="sub small">{tr('펜타스크 비밀번호가 없다면 로그아웃 후 비밀번호 찾기에서 먼저 설정해 주세요.')}</p>}
      </section>
    )
  }
  if (!link) {
    return <section ref={section} tabIndex={-1} className="google-auth google-login" aria-label={tr('Google 로그인')}>
      <GoogleLoginSlot>
        <div className="google-button-host" ref={host} style={{ margin: 0 }} />
        {(stage === 'idle' || stage === 'preparing') && <span className="sub small" role="status">{tr('Google 버튼을 준비하고 있어요.')}</span>}
        {stage === 'sending' && <span role="status">{tr('Google 계정을 확인하고 있어요.')}</span>}
        {canRetry && <button type="button" className="btn-secondary" onClick={start}>{tr('다시 시도')}</button>}
      </GoogleLoginSlot>
      {error && <p className="error" role="alert">{trServer(error)}</p>}
      <GoogleLoginHelp refresh={stage === 'ready' ? start : undefined} />
    </section>
  }
  return (
    <section ref={section} tabIndex={-1} className="panel google-auth" aria-label={tr('Google 계정 연결')}>
      <h2>{tr('Google 계정 연결')}</h2>
      <div className="google-button-host" ref={host} />
      {stage !== 'linked' && stage !== 'conflict' && <p className="sub small">{tr('연결할 본인 Google 계정을 선택하세요. 이메일이 다르면 기존 펜타스크 비밀번호로 확인해요. 연결해도 비밀번호는 바뀌지 않아요.')}</p>}
      {error && <p className="error" role="alert">{trServer(error)}</p>}
      {stage === 'linked' ? <p role="status">{tr('Google 계정이 연결되어 있어요.')}</p> : <>
        {stage === 'preparing' && <p role="status">{tr('Google 버튼을 준비하고 있어요.')}</p>}
        {stage === 'sending' && <p role="status">{tr('Google 계정을 확인하고 있어요.')}</p>}
        {stage === 'ready' && <p className="sub small">{tr('위 버튼에서 계정을 선택하세요. 팝업을 닫았거나 버튼이 보이지 않으면 새로 불러올 수 있어요.')}</p>}
        {(stage === 'idle' || stage === 'ready' || canRetry) && (
          <button type="button" className="btn-secondary" onClick={start}>
            {canRetry ? tr('다시 시도') : stage === 'ready' ? tr('버튼 새로 불러오기') : tr('Google 계정 연결하기')}
          </button>
        )}
      </>}
      {(stage === 'linked' || stage === 'conflict') && <>
        <p className="sub small">{stage === 'conflict' ? tr('두 아이디가 모두 본인 것이라면 아래에서 연동하세요. 다른 Google 계정을 선택하려면 다시 시도를 누르세요.')
          : tr('네이버 등 다른 이메일로 가입한 아이디에 일정이 있나요? 두 아이디를 연동하면 Google로 기존 일정을 열 수 있어요.')}</p>
        <GooglePairButton email={props.userEmail} />
      </>}
    </section>
  )
}
