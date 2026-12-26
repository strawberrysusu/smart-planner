import { tr, trServer } from './i18n'
import { useEffect, useRef, useState } from 'react'
import GoogleAuth, { type GoogleLoginState } from './GoogleAuth'
import { getCurrentUserId, login, startSocialLogin, type RecoveryChallenge, type User } from './api'
import { authorizationUrl, hasSocialCallback, type SocialProvider } from './socialCallback'
import { SocialButtons, SocialReturnFlow } from './SocialLogin'
import AccountRecovery from './AccountRecovery'
import { AuthField } from './AuthField'
import { emailError, useAuthErrors } from './useAuthErrors'
import { PentaskLogo } from './ui/components/PentaskLogo'
import AuthPolicies from './AuthPolicies'
import PasswordRecovery from './PasswordRecovery'
import EmailLogin from './EmailLogin'
import RememberMe from './RememberMe'
import { LANGUAGE_NATIVE, settingsText } from './settingsI18n'
import { useSettingsPreferences, type SettingsLanguage } from './settingsPreferences'

import { LOGIN_INTRO } from './loginCopy'

type Props = {
  notice: string
  onLoggedIn: (user: User, method?: 'google' | 'email') => void
  onGoSignup: () => void
}

function LoginForm({ notice, onLoggedIn, onGoSignup }: Props) {
  const { preferences: { language }, update } = useSettingsPreferences()
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [rememberMe, setRememberMe] = useState(false)
  const [recovering, setRecovering] = useState(false)
  const [pending, setPending] = useState<(RecoveryChallenge & { method?: 'google' | 'email' }) | null>(null)
  const [returning, setReturning] = useState(hasSocialCallback)
  const [redirecting, setRedirecting] = useState(false)
  const [emailMode, setEmailMode] = useState(false)
  const { form, errors, report, clear, message, setMessage } = useAuthErrors()
  const [sending, setSending] = useState(false)
  const [googleState, setGoogleState] = useState<GoogleLoginState>('idle')
  const [focusEmail, setFocusEmail] = useState(false)
  const loginLock = useRef(false)
  const confirming = googleState === 'confirm' || googleState === 'confirming'
  const busy = sending || redirecting || googleState !== 'idle'
  const socialAttempt = useRef<AbortController | null>(null)

  useEffect(() => () => socialAttempt.current?.abort(), [])

  async function startSocial(provider: SocialProvider) {
    if (busy || loginLock.current || getCurrentUserId() !== null) return
    loginLock.current = true
    setRedirecting(true)
    setPassword('')
    report()
    const attempt = new AbortController()
    socialAttempt.current = attempt
    const { signal } = attempt
    function resume() {
      if (signal.aborted) return
      attempt.abort()
      loginLock.current = false
      setRedirecting(false)
    }
    window.addEventListener('keydown', event => { if (event.key === 'Escape') resume() }, { signal })
    window.addEventListener('pageshow', event => { if (event.persisted) resume() }, { signal })
    try {
      const result = await startSocialLogin(provider, rememberMe)
      if (signal.aborted || getCurrentUserId() !== null) return resume()
      const url = result.ok && authorizationUrl(provider, result.data?.url)
      if (!url) throw new Error()
      const navigation = (window as Window & { navigation?: EventTarget }).navigation
      navigation?.addEventListener('navigateerror', resume, { signal })
      // 브라우저의 중지 버튼으로 이동을 취소해도 이벤트가 오지 않을 수 있다.
      const timer = window.setTimeout(resume, 10_000)
      signal.addEventListener('abort', () => window.clearTimeout(timer), { once: true })
      window.location.assign(url)
    } catch {
      if (signal.aborted) return
      resume()
      setMessage(tr('로그인을 마치지 못했어요. 다시 시도해 주세요.'))
    }
  }

  function offerRecovery(challenge: RecoveryChallenge, method?: 'google' | 'email') {
    loginLock.current = true
    setPassword('')
    report()
    setPending({ ...challenge, method })
  }

  function backToLogin(error = '') {
    setReturning(false)
    setSending(false)
    setEmailMode(false)
    onLoginState('idle', 'email')
    setMessage(error)
    setPending(null)
  }

  function onLoginState(state: GoogleLoginState, focus?: 'email') {
    if (state === 'sending' && loginLock.current) return false
    loginLock.current = state !== 'idle'
    setFocusEmail(focus === 'email')
    if (state === 'confirm') {
      setPassword('')
      report()
    }
    setGoogleState(state)
    return true
  }

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    if (busy || loginLock.current || getCurrentUserId() !== null) return
    if (report({ email: emailError(email), password: password.trim() ? undefined : tr('비밀번호를 입력해 주세요.') })) return
    loginLock.current = true
    setSending(true)
    const result = await login(email.trim(), password, rememberMe)
    if (result.recovery) return offerRecovery(result.recovery, 'email')
    if (result.ok && result.data !== null) {
      onLoggedIn(result.data, 'email')
      return
    }
    loginLock.current = false
    setSending(false)
    setMessage(result.message)
  }

  function openEmailLogin() {
    if (busy || loginLock.current || getCurrentUserId() !== null) return
    report()
    setPassword('')
    setEmailMode(true)
  }

  if (pending) {
    return <main className="card auth-card">
      <h1><PentaskLogo className="login-mark" />pentask</h1>
      <AccountRecovery challenge={pending} onBack={backToLogin} onLoggedIn={user => onLoggedIn(user, pending.method)} />
    </main>
  }

  if (returning) {
    return <main className="card auth-card">
      <h1><PentaskLogo className="login-mark" />pentask</h1>
      <SocialReturnFlow onLoggedIn={onLoggedIn} onRecovery={offerRecovery} onBack={backToLogin} />
    </main>
  }

  const entry = !emailMode && !confirming
  return (
    <main className={entry ? 'card auth-card login-entry' : 'card auth-card'}>
      {entry && <label className="login-language">
        <span className="material-symbols-outlined" aria-hidden="true">language</span>
        <select aria-label={settingsText(language).language} value={language} disabled={busy}
          onChange={event => {
            report()
            void update('language', event.target.value as SettingsLanguage)
          }}>
          {Object.entries(LANGUAGE_NATIVE).map(([code, { name }]) =>
            <option key={code} value={code} lang={code}>{name}</option>)}
        </select>
      </label>}
      <h1><PentaskLogo className="login-mark" />pentask</h1>
      <p className={entry ? 'sr-only' : 'login-intro'}>{tr(LOGIN_INTRO)}</p>
      {notice !== '' && <p className="notice" role="status">{trServer(notice)}</p>}
      {emailMode ? (
        <EmailLogin initialEmail={email.trim()} rememberMe={rememberMe} onRememberMeChange={setRememberMe}
          onLoggedIn={user => onLoggedIn(user, 'email')}
          onRecovery={challenge => offerRecovery(challenge, 'email')}
          onBack={() => { setMessage(''); setEmailMode(false) }} />
      ) : <>
        <form className="login-password" ref={form} onSubmit={submit} noValidate>
          {!confirming && <>
            <AuthField name="email" label={tr('이메일')} placeholder={tr('이메일')} type="email" autoFocus={focusEmail} autoComplete="username"
              value={email} onChange={event => { setEmail(event.target.value); clear('email') }}
              disabled={busy} error={errors.email} />
            <AuthField name="password" label={tr('비밀번호')} placeholder={tr('비밀번호')} type="password" iconToggle autoComplete="current-password"
              value={password} onChange={event => { setPassword(event.target.value); clear('password') }}
              disabled={busy} error={errors.password} />
          </>}
          <RememberMe checked={rememberMe} onChange={setRememberMe}
            disabled={busy && googleState !== 'confirm'} />
          {message && <p className="auth-error" role="alert">{message}</p>}
          <button type="submit" disabled={busy} hidden={confirming}>
            {sending || redirecting ? tr('확인 중...') : tr('로그인')}
          </button>
        </form>
        {!confirming && <div className="login-methods">
          <button type="button" className="link auth-switch" aria-label={tr('처음이면 회원가입')} disabled={busy} onClick={onGoSignup}>
            <strong>{tr('회원가입')}</strong>
          </button>
          <button type="button" className="auth-recover" disabled={busy}
            onClick={() => { setPassword(''); setRecovering(true) }}>{tr('비밀번호 찾기')}</button>
          <button type="button" className="auth-email-login" disabled={busy} onClick={openEmailLogin}>
            {tr('이메일 인증번호로 로그인')}
          </button>
        </div>}
        <div className={confirming ? undefined : 'login-providers'}>
          {!confirming && <SocialButtons disabled={busy} onStart={startSocial} />}
          {!sending && !redirecting && !recovering && (
            <GoogleAuth purpose="login" rememberMe={rememberMe} onLoggedIn={user => onLoggedIn(user, 'google')}
              onResetPassword={address => { setEmail(address); setRecovering(true) }}
              onRecovery={challenge => offerRecovery(challenge, 'google')} onLoginState={onLoginState} />
          )}
        </div>
        {recovering && <PasswordRecovery initialEmail={email.trim()} onClose={() => setRecovering(false)}
          onEmailLogin={address => { setEmail(address); setRecovering(false); openEmailLogin() }} />}
      </>}
      <div className="login-footer">
        {!confirming && <AuthPolicies />}
        <a className="auth-practice" href="/java-practice.html" target="_blank" rel="noopener noreferrer"
          aria-labelledby="java-practice-title" aria-describedby="java-practice-hint">
          {!entry && <span>{tr('기타 체험')}</span>}
          <span id="java-practice-title">{tr('자바 체험 학습')}</span>
          <span id="java-practice-hint" className="sr-only">{tr('가입 없이 새 탭에서 열기')}</span>
          <span aria-hidden="true">↗</span>
        </a>
      </div>
    </main>
  )
}

export default LoginForm
