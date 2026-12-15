// 이 파일 한눈에 보기: GoogleAuth.tsx
//
// Google 버튼이 준비되는 과정이에요. 같은 부품을 두 화면에서 서로 다른 목적으로 사용해요.
// LoginForm → 로그인할 때 기존 이메일은 비밀번호를 확인한 뒤 연결하고, 새 계정은 사용자가 가입을 선택해야 만들어요.
// SettingsPage → purpose가 link이면 로그인한 회원의 계정에 Google을 연결해요. 새 로그인으로 바꾸지 않아요.
//
// 로그인 화면에서는 설정이 켜진 경우 공식 버튼을 미리 준비하고, 설정 화면에서는 연결을 요청한 뒤 준비해요.
// 두 경우 모두 Google 계정 확인 결과를 받은 뒤에만 서버에 인증을 요청해요.

import { tr } from './i18n'
import { useCallback, useEffect, useLayoutEffect, useRef, useState, type SubmitEvent } from 'react'
import AuthPolicies from './AuthPolicies'
import { getCurrentUserId, googleChoose, googleConfig, googleConfirm, googleConnect, googleLink, googleLinkConfirm,
  googleLogin, googleNonce, googleSignup, googleStatus,
  type ApiResult, type GoogleAccountChoice, type User } from './api'
import { loadGoogleIdentity, renderGooglePopup } from './googleIdentity'
import { GoogleLoginHelp, GoogleLoginSlot, UnavailableGoogleLogin } from './GoogleLoginEntry'
import { GooglePairButton } from './ui/components/ScheduleAccountHelp'

// |로 나눈 두 가지 입력 중 어느 것을 쓸지는 purpose로 구별해요. 로그인에는 체크 값과 결과를 받을 함수가 필요하고
// 연결에는 어떤 회원의 설정 창인지 나타낼 번호가 필요해요. 타입은 실수로 두 가지를 섞어 쓰는 걸 줄여 줘요.
export type GoogleLoginState = 'idle' | 'sending' | 'confirm' | 'confirming'
type Props = { purpose: 'login'; rememberMe: boolean; onLoggedIn: (user: User) => void; onLoginState: (state: GoogleLoginState, focus?: 'email') => boolean }
  | { purpose: 'link'; userId: number; userEmail: string }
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
  const [clientId, setClientId] = useState<string | null>(null)
  const [configError, setConfigError] = useState('')
  const [reload, setReload] = useState(0)
  // stage는 지금 어떤 내용을 보여 줄지 정해요. 준비 전 idle → 준비 중 preparing → 선택 가능 ready →
  // 서버로 보내는 중 sending 순으로 바뀌어요. 연결이 끝나면 linked, 실패하면 error를 통해 재시도 버튼을 보여 줘요.
  const [stage, setStage] = useState<Stage>('idle')
  const [error, setError] = useState('')
  const [challenge, setChallenge] = useState<Challenge | null>(null)
  const email = useRef<HTMLInputElement>(null)
  const password = useRef<HTMLInputElement>(null)
  const submitting = useRef(false)
  const section = useRef<HTMLElement>(null)
  // host.current는 아래 div의 실제 화면 요소를 가리켜요. 구글 도구가 버튼을 그릴 자리예요.
  // generation은 발급한 시도 번호, latest는 가장 최근 화면에서 받은 값이에요. 화면을 다시 그려도 번호를 유지해요.
  const host = useRef<HTMLDivElement>(null)
  const [prepared, setPrepared] = useState<{ seq: number; deadline: number } | null>(null)
  const generation = useRef(0)
  const latest = useRef(props)
  const expectedId = props.purpose === 'link' ? props.userId : null
  // 팝업을 연 후 변경한 로그인 유지 값도 반영한다. 이전 화면·버튼의 콜백은 무효다.
  useLayoutEffect(() => { latest.current = props })
  useLayoutEffect(() => () => { generation.current++ }, [expectedId])
  useLayoutEffect(() => {
    if (stage !== 'confirm') return
    if (email.current && !email.current.value) email.current.focus()
    else (password.current ?? section.current)?.focus()
  }, [stage, challenge])

  useEffect(() => {
    let active = true
    // 설정 조회에 실패한 경우와 정상 조회했지만 꺼져 있는 경우를 구분해요. 전자는 다시 확인할 수 있게 해요.
    // await 앞뒤로 계정이 달라질 수 있어요. 예전 계정의 연결 상태를 새 회원에게 보여 주지 않도록 번호도 비교해요.
    async function load() {
      const result = await googleConfig()
      if (!active || getCurrentUserId() !== expectedId) return
      if (!result.ok || typeof result.data?.enabled !== 'boolean') {
        setConfigError(expectedId === null ? tr(googleUnavailable) : result.message || tr('연결 설정을 확인하지 못했어요.'))
        return
      }
      const id = result.data.enabled && typeof result.data.clientId === 'string' ? result.data.clientId.trim() : ''
      if (result.data.enabled && !id) {
        setConfigError(tr('Google 로그인 설정을 확인하지 못했어요.'))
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
    // 처음 준비하면 1번, 새로 시도하면 2번이에요. 뒤늦게 1번 팝업에서 답이 와도 current()가 거짓이면 버려요.
    // ++가 앞에 있어 번호를 먼저 1 늘린 뒤 변수에 담아요. current는 그때의 seq를 기억하는 작은 함수예요.
    const seq = ++generation.current
    const current = () => generation.current === seq && getCurrentUserId() === expectedId
    host.current.replaceChildren()
    setError('')
    setStage('preparing')
    // 실패한 버튼과 번호를 정리해요. 안내를 보여 준 뒤 다시 누르면 새로운 시도로 시작할 수 있어요.
    function fail(message: string, next: 'error' | 'conflict' = 'error') {
      if (!current()) return
      generation.current++
      host.current?.replaceChildren()
      setError(message)
      setStage(next)
    }
    // 아래에서 renderGooglePopup에 넘겨 두는 콜백이에요. 여기 정의했다고 바로 로그인되지는 않아요.
    // 연결 성공(204)에는 응답 본문이 없어요. 로그인 성공(200)은 받은 회원 정보를 부모 화면에 전달해야 해요.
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
      // SDK는 외부 서비스가 제공하는 도구 모음이에요. 준비한 버튼이 이 요청과 짝을 이루도록 nonce를 함께 넘겨요.
      // 도구 다운로드에 실패하면 catch가 안내하고, 서버가 거절하면 result.ok를 확인한 뒤 fail을 호출해요.
      const sdk = await loadGoogleIdentity()
      if (!current()) return
      const deadline = Date.now() + nonceLifetime
      const result = await googleNonce(props.purpose)
      if (!current() || !host.current) return
      const nonce = result.data?.nonce
      if (!result.ok || typeof nonce !== 'string' || !nonce.trim() || Date.now() >= deadline) {
        return fail(expectedId === null && (result.status === 0 || result.status >= 500)
          ? tr(googleUnavailable) : result.message || tr('인증을 준비하지 못했어요. 다시 시도해 주세요.'))
      }
      if (props.purpose === 'login') setPrepared({ seq, deadline })
      setStage('ready')
      renderGooglePopup(sdk, host.current, clientId, nonce, credential => accept(credential, nonce, deadline))
    } catch (err) {
      fail(err instanceof Error ? err.message : tr('Google 버튼을 준비하지 못했어요. 다시 시도해 주세요.'))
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
    const { seq, deadline } = prepared
    const current = () => generation.current === seq && !submitting.current && getCurrentUserId() === null
    function refreshExpired() {
      if (!current() || document.hidden || Date.now() < deadline) return
      generation.current++
      host.current?.replaceChildren()
      setStage('idle')
    }
    const timer = setTimeout(refreshExpired, Math.max(0, deadline - Date.now()))
    const renderCheck = setTimeout(() => {
      if (!current() || host.current?.childElementCount) return
      generation.current++
      setError(tr('Google 버튼이 표시되지 않아요. 브라우저 차단 설정을 확인하거나 이메일로 로그인해 주세요.'))
      setStage('error')
    }, 10_000)
    document.addEventListener('visibilitychange', refreshExpired)
    window.addEventListener('pageshow', refreshExpired)
    return () => {
      clearTimeout(timer)
      clearTimeout(renderCheck)
      document.removeEventListener('visibilitychange', refreshExpired)
      window.removeEventListener('pageshow', refreshExpired)
    }
  }, [expectedId, stage, prepared])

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
      } else endConfirmation(tr('{0} Google 인증을 다시 시작해 주세요.', reason))
    }
  }

  const link = props.purpose === 'link'
  const canRetry = stage === 'error' || stage === 'conflict'
  if (configError) {
    const retry = <button type="button" className="btn-secondary" onClick={() => { setConfigError(''); setClientId(null); setReload(n => n + 1) }}>{link ? tr('연결 상태 다시 확인') : tr('로그인 옵션 다시 확인')}</button>
    return link ? <div className="google-auth"><p className="error" role="alert">{configError}</p>{retry}</div>
      : <UnavailableGoogleLogin hint={configError} error retry={retry} />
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
          {error && <p id="google-confirm-error" className="error" role="alert">{error}</p>}
          {sending && <p role="status">{tr('비밀번호를 확인하고 있어요.')}</p>}
          <button type="submit" className="btn-primary" disabled={sending}>{link ? tr('Google 연결 완료') : tr('연결하고 로그인')}</button>
          <button type="button" className="btn-secondary" disabled={sending} onClick={() => endConfirmation()}>{tr('취소')}</button>
        </form>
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
      {error && <p className="error" role="alert">{error}</p>}
      <GoogleLoginHelp refresh={stage === 'ready' ? start : undefined} />
    </section>
  }
  return (
    <section ref={section} tabIndex={-1} className="panel google-auth" aria-label={tr('Google 계정 연결')}>
      <h2>{tr('Google 계정 연결')}</h2>
      <div className="google-button-host" ref={host} />
      {stage !== 'linked' && stage !== 'conflict' && <p className="sub small">{tr('연결할 본인 Google 계정을 선택하세요. 이메일이 다르면 기존 펜타스크 비밀번호로 확인해요. 연결해도 비밀번호는 바뀌지 않아요.')}</p>}
      {error && <p className="error" role="alert">{error}</p>}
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
