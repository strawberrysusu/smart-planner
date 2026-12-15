import { tr, trRich } from './i18n'
import { useRef, useState } from 'react'
import GoogleAuth, { type GoogleLoginState } from './GoogleAuth'
import { getCurrentUserId, login, type User } from './api'
import { AuthField } from './AuthField'
import { emailError, useAuthErrors } from './useAuthErrors'
import { PentaskLogo } from './ui/components/PentaskLogo'
import AuthPolicies from './AuthPolicies'
import PasswordRecovery from './PasswordRecovery'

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
  const [details, setDetails] = useState(false)
  const { form, errors, report, clear, message, setMessage } = useAuthErrors()
  const [sending, setSending] = useState(false)
  const [googleState, setGoogleState] = useState<GoogleLoginState>('idle')
  const [focusEmail, setFocusEmail] = useState(false)
  const loginLock = useRef(false)
  const confirming = googleState === 'confirm' || googleState === 'confirming'
  const busy = sending || googleState !== 'idle'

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
    if (result.ok && result.data !== null) {
      onLoggedIn(result.data, 'email')
      return
    }
    loginLock.current = false
    setSending(false)
    setMessage(result.message)
  }

  return (
    <main className="card auth-card">
      <h1><PentaskLogo className="login-mark" />pentask</h1>
      <p className="login-intro">{tr(LOGIN_INTRO)}</p>
      {notice !== '' && <p className="notice" role="status">{notice}</p>}
      <form ref={form} onSubmit={submit} noValidate>
        {!confirming && <>
          <AuthField name="email" label={tr('이메일')} type="email" autoFocus={focusEmail} autoComplete="username"
            value={email} onChange={event => { setEmail(event.target.value); clear('email') }}
            disabled={busy} error={errors.email} />
          <AuthField name="password" label={tr('비밀번호')} type="password" autoComplete="current-password"
            value={password} onChange={event => { setPassword(event.target.value); clear('password') }}
            disabled={busy} error={errors.password} />
        </>}
        <div className="auth-remember">
          <label className="remember-login">
            <input type="checkbox" checked={rememberMe} onChange={event => setRememberMe(event.target.checked)}
              disabled={busy && googleState !== 'confirm'} aria-describedby="remember-login-help" />
            {tr('이 기기에서 로그인 유지')}
          </label>
          <button className="auth-details" type="button" aria-expanded={details} aria-controls="remember-login-details"
            onClick={() => setDetails(!details)}>{details ? tr('접기') : tr('자세히')}</button>
          <p id="remember-login-help" className="auth-hint">{tr('개인 기기에서만 선택하세요.')}</p>
          <p id="remember-login-details" className="auth-hint" hidden={!details}>
            {tr('선택하면 브라우저를 닫아도 로그인이 유지돼요. 공용 PC에서는 선택하지 말고 사용 후 꼭 로그아웃하세요.')}
          </p>
        </div>
        {message && <p className="auth-error" role="alert">{message}</p>}
        <button type="submit" disabled={busy} hidden={confirming}>
          {sending ? tr('확인 중...') : tr('로그인')}
        </button>
      </form>
      {!sending && (
        <GoogleAuth purpose="login" rememberMe={rememberMe} onLoggedIn={user => onLoggedIn(user, 'google')} onLoginState={onLoginState} />
      )}
      <button type="button" className="link auth-switch" aria-label={tr('처음이면 회원가입')} disabled={busy} hidden={confirming} onClick={onGoSignup}>
        {trRich('처음이면 {0}', <strong key="signup">{tr('회원가입')}</strong>)}
      </button>
      {!confirming && <button type="button" className="auth-recover" disabled={busy}
        onClick={() => { setPassword(''); setRecovering(true) }}>{tr('비밀번호를 잊으셨나요?')}</button>}
      {recovering && <PasswordRecovery initialEmail={email.trim()} onClose={() => setRecovering(false)} />}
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
