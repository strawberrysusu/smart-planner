import { tr, trRich } from './i18n'
import { useRef, useState } from 'react'
import GoogleAuth, { type GoogleLoginState } from './GoogleAuth'
import { getCurrentUserId, login, type RecoveryChallenge, type User } from './api'
import AccountRecovery from './AccountRecovery'
import { AuthField } from './AuthField'
import { emailError, useAuthErrors } from './useAuthErrors'
import { PentaskLogo } from './ui/components/PentaskLogo'
import AuthPolicies from './AuthPolicies'
import PasswordRecovery from './PasswordRecovery'
import EmailLogin from './EmailLogin'
import RememberMe from './RememberMe'

import { LOGIN_INTRO } from './loginCopy'

type Props = {
  notice: string
  onLoggedIn: (user: User, method?: 'google' | 'email') => void
  onGoSignup: () => void
}

function LoginForm({ notice, onLoggedIn, onGoSignup }: Props) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [rememberMe, setRememberMe] = useState(false)
  const [recovering, setRecovering] = useState(false)
  const [pending, setPending] = useState<(RecoveryChallenge & { method: 'google' | 'email' }) | null>(null)
  const [emailMode, setEmailMode] = useState(false)
  const { form, errors, report, clear, message, setMessage } = useAuthErrors()
  const [sending, setSending] = useState(false)
  const [googleState, setGoogleState] = useState<GoogleLoginState>('idle')
  const [focusEmail, setFocusEmail] = useState(false)
  const loginLock = useRef(false)
  const confirming = googleState === 'confirm' || googleState === 'confirming'
  const busy = sending || googleState !== 'idle'

  function offerRecovery(challenge: RecoveryChallenge, method: 'google' | 'email') {
    loginLock.current = true
    setPassword('')
    report()
    setPending({ ...challenge, method })
  }

  function backToLogin(error = '') {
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

  return (
    <main className="card auth-card">
      <h1><PentaskLogo className="login-mark" />pentask</h1>
      <p className="login-intro">{tr(LOGIN_INTRO)}</p>
      {notice !== '' && <p className="notice" role="status">{notice}</p>}
      {emailMode ? (
        <EmailLogin initialEmail={email.trim()} rememberMe={rememberMe} onRememberMeChange={setRememberMe}
          onLoggedIn={user => onLoggedIn(user, 'email')}
          onRecovery={challenge => offerRecovery(challenge, 'email')}
          onBack={() => { setMessage(''); setEmailMode(false) }} />
      ) : <>
        <form ref={form} onSubmit={submit} noValidate>
          {!confirming && <>
            <AuthField name="email" label={tr('이메일')} type="email" autoFocus={focusEmail} autoComplete="username"
              value={email} onChange={event => { setEmail(event.target.value); clear('email') }}
              disabled={busy} error={errors.email} />
            <AuthField name="password" label={tr('비밀번호')} type="password" autoComplete="current-password"
              value={password} onChange={event => { setPassword(event.target.value); clear('password') }}
              disabled={busy} error={errors.password} />
          </>}
          <RememberMe checked={rememberMe} onChange={setRememberMe}
            disabled={busy && googleState !== 'confirm'} />
          {message && <p className="auth-error" role="alert">{message}</p>}
          <button type="submit" disabled={busy} hidden={confirming}>
            {sending ? tr('확인 중...') : tr('로그인')}
          </button>
        </form>
        {!confirming && <button type="button" className="auth-email-login" disabled={busy} onClick={openEmailLogin}>
          {tr('이메일 인증번호로 로그인')}
        </button>}
        {!sending && !emailMode && (
          <GoogleAuth purpose="login" rememberMe={rememberMe} onLoggedIn={user => onLoggedIn(user, 'google')}
            onRecovery={challenge => offerRecovery(challenge, 'google')} onLoginState={onLoginState} />
        )}
        <button type="button" className="link auth-switch" aria-label={tr('처음이면 회원가입')} disabled={busy} hidden={confirming} onClick={onGoSignup}>
          {trRich('처음이면 {0}', <strong key="signup">{tr('회원가입')}</strong>)}
        </button>
        {!confirming && <button type="button" className="auth-recover" disabled={busy}
          onClick={() => { setPassword(''); setRecovering(true) }}>{tr('비밀번호를 잊으셨나요?')}</button>}
        {recovering && <PasswordRecovery initialEmail={email.trim()} onClose={() => setRecovering(false)} />}
      </>}
      {!confirming && <AuthPolicies />}
      <a className="auth-practice" href="/java-practice.html" target="_blank" rel="noopener noreferrer"
        aria-labelledby="java-practice-title" aria-describedby="java-practice-hint">
        <span>{tr('기타 체험')}</span>
        <span id="java-practice-title">{tr('자바 체험 학습')}</span>
        <span id="java-practice-hint" className="sr-only">{tr('가입 없이 새 탭에서 열기')}</span>
        <span aria-hidden="true">↗</span>
      </a>
    </main>
  )
}

export default LoginForm
