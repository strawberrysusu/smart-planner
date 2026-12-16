import { tr, trServer } from './i18n'
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { AuthField } from './AuthField'
import { emailLoginConfig, requestEmailLoginCode, verifyEmailLoginCode, type User } from './api'
import { emailError, useAuthErrors } from './useAuthErrors'
import RememberMe from './RememberMe'
import LocalMailOutbox from './LocalMailOutbox'
import './EmailLogin.css'

type Props = {
  initialEmail: string
  rememberMe: boolean
  onRememberMeChange: (checked: boolean) => void
  onLoggedIn: (user: User) => void
  onBack: () => void
}

type Step = 'checking' | 'retry' | 'unavailable' | 'email' | 'code'
type Errors = { email?: string; code?: string }

export default function EmailLogin({ initialEmail, rememberMe, onRememberMeChange, onLoggedIn, onBack }: Props) {
  const [step, setStep] = useState<Step>('checking')
  const [email, setEmail] = useState(initialEmail.trim())
  const [code, setCode] = useState('')
  const [notice, setNotice] = useState('')
  const [sentEmail, setSentEmail] = useState('')
  const [sentAt, setSentAt] = useState(0)
  const [now, setNow] = useState(() => Date.now())
  const [limitUntil, setLimitUntil] = useState(0)
  const [attempts, setAttempts] = useState(0)
  const [busy, setBusy] = useState<'request' | 'verify' | null>(null)
  const { form, errors, report, clear, message, setMessage } = useAuthErrors()
  const locked = useRef(false)

  const trimmedEmail = email.trim()
  const sameEmail = sentEmail !== '' && trimmedEmail.toLowerCase() === sentEmail
  const deadline = Math.max(limitUntil, sameEmail ? sentAt + 60_000 : 0)
  const wait = Math.max(0, Math.ceil((deadline - now) / 1000))
  const expiresAt = sentAt + 600_000
  const expired = sentAt > 0 && now >= expiresAt
  const exhausted = attempts >= 5
  const validRequest = sameEmail && sentAt > 0 && !expired && !exhausted
  const ticking = wait > 0 || ((step === 'email' || step === 'code') && validRequest)

  useEffect(() => {
    if (step !== 'checking') return
    let active = true
    emailLoginConfig().then(result => {
      if (!active) return
      if (result.status === 503 || (result.ok && result.data?.enabled === false)) {
        setNotice(result.data?.message ? trServer(result.data.message) : result.message)
        setStep('unavailable')
      } else if (result.ok && result.data?.enabled === true) {
        setNow(Date.now())
        setStep('email')
      } else {
        setMessage(result.message || tr('이메일 로그인 설정을 확인할 수 없어요.'))
        setStep('retry')
      }
    })
    return () => { active = false }
  }, [step, setMessage])

  useEffect(() => {
    if (!ticking) return
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [ticking])

  useLayoutEffect(() => {
    if (step === 'email') form.current?.querySelector<HTMLInputElement>('input[name="email"]')?.focus()
    else if (step === 'code') form.current?.querySelector<HTMLInputElement>('input[name="code"]')?.focus()
  }, [step, sentAt, form])

  async function sendCode() {
    if (locked.current || wait > 0) return
    if (report({ email: emailError(trimmedEmail) })) return
    locked.current = true
    setBusy('request')
    const result = await requestEmailLoginCode(trimmedEmail)
    locked.current = false
    setBusy(null)
    const time = Date.now()
    setNow(time)
    if (result.ok && result.status === 200 && typeof result.data?.message === 'string') {
      setNotice(trServer(result.data.message))
      setAttempts(0)
      setSentAt(time)
      setSentEmail(trimmedEmail.toLowerCase())
      setLimitUntil(0)
      setCode('')
      setStep('code')
      return
    }
    if (result.status === 503) {
      setNotice(result.message)
      setStep('unavailable')
      return
    }
    if (result.status === 400) {
      report({ email: result.message })
      return
    }
    if (result.status === 429) setLimitUntil(time + 60_000)
    setMessage(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
  }

  async function verify() {
    if (locked.current || !validRequest) return
    if (Date.now() >= expiresAt) {
      setNow(Date.now())
      return
    }
    const issues: Errors = {}
    if (!/^\d{6}$/.test(code)) issues.code = tr('인증번호는 숫자 6자리로 입력해 주세요.')
    if (report(issues)) return
    locked.current = true
    setBusy('verify')
    const result = await verifyEmailLoginCode(trimmedEmail, code, rememberMe)
    locked.current = false
    setBusy(null)
    setNow(Date.now())
    if (result.ok && result.status === 200 && result.data !== null) {
      onLoggedIn(result.data)
      return
    }
    if (result.status === 503) {
      setNotice(result.message)
      setStep('unavailable')
      return
    }
    if (result.status === 400) {
      setAttempts(count => count + 1)
      report({ code: result.message })
      return
    }
    setMessage(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
  }

  const requestText = busy === 'request'
    ? tr('요청 중…')
    : wait > 0
      ? tr('{0}초 후 다시 요청', wait)
      : step === 'code' ? tr('인증번호 다시 받기') : tr('인증번호 받기')

  if (step === 'checking') {
    return <div className="email-login">
      <p className="email-login-status" role="status">{tr('이메일 로그인을 확인하고 있어요.')}</p>
    </div>
  }

  if (step === 'unavailable') {
    return <div className="email-login">
      <p className="email-login-status" role="status">{notice || tr('현재 이메일로 로그인할 수 없어요.')}</p>
      <button type="button" className="auth-email-back" onClick={onBack}>{tr('비밀번호로 로그인')}</button>
    </div>
  }

  if (step === 'retry') {
    return <div className="email-login">
      <p className="email-login-status" role="alert">{message}</p>
      <button type="button" className="auth-email-main" onClick={() => { setMessage(''); setStep('checking') }}>
        {tr('다시 확인하기')}
      </button>
      <button type="button" className="auth-email-back" onClick={onBack}>{tr('비밀번호로 로그인')}</button>
    </div>
  }

  return <div className="email-login">
    <form ref={form} noValidate aria-busy={busy !== null} onSubmit={event => {
      event.preventDefault()
      event.stopPropagation()
      void (step === 'email' ? sendCode() : verify())
    }}>
      {step === 'email' ? <>
        <h2 className="email-login-title">{tr('이메일로 로그인')}</h2>
        <p className="email-login-lead">{tr('가입한 이메일로 6자리 인증번호를 보내드려요.')}</p>
        <AuthField name="email" label={tr('이메일')} type="email" autoFocus autoComplete="username"
          value={email} disabled={busy !== null} error={errors.email}
          onChange={event => {
            setEmail(event.target.value)
            clear('email')
            setNow(Date.now())
          }} />
        <RememberMe checked={rememberMe} onChange={onRememberMeChange} disabled={busy !== null} />
        {message && <p className="auth-error" role="alert">{message}</p>}
        <button type="submit" disabled={busy !== null || wait > 0}>{requestText}</button>
        {validRequest && <button type="button" className="auth-recover" disabled={busy !== null}
          onClick={() => { setCode(''); report({}); setStep('code') }}>{tr('인증번호 입력으로 돌아가기')}</button>}
      </> : <>
        <h2 className="email-login-title">{tr('인증번호 입력')}</h2>
        <div className="email-login-address">
          <strong><bdi>{trimmedEmail}</bdi></strong>
          <button type="button" disabled={busy !== null}
            onClick={() => { setCode(''); report({}); setNow(Date.now()); setStep('email') }}>{tr('이메일 변경')}</button>
        </div>
        <p className="email-login-status" role="status">
          {tr('{0} 메일이 보이지 않으면 스팸함도 확인하세요.', notice)}
        </p>
        <AuthField name="code" label={tr('인증번호')} type="text" inputMode="numeric" autoComplete="one-time-code"
          autoCapitalize="none" spellCheck={false} maxLength={6} autoFocus value={code} disabled={busy !== null}
          error={errors.code} hint={tr('숫자 6자리 · 10분간 유효 · 최대 5회 시도')}
          onChange={event => {
            setCode(event.target.value.replace(/[^0-9]/g, '').slice(0, 6))
            clear('code')
          }} />
        {exhausted && <p className="auth-error" role="alert">{tr('5회 시도했어요. 새 인증번호를 요청해 주세요.')}</p>}
        {!exhausted && expired && <p className="auth-error" role="alert">{tr('인증번호가 만료됐어요. 새 번호를 요청해 주세요.')}</p>}
        <LocalMailOutbox key={sentAt} kind="email-login" email={sentEmail}
          onUseCode={value => { setCode(value); clear('code') }} />
        <RememberMe checked={rememberMe} onChange={onRememberMeChange} disabled={busy !== null} />
        {message && <p className="auth-error" role="alert">{message}</p>}
        <button type="submit" disabled={busy !== null || !validRequest}>
          {busy === 'verify' ? tr('확인 중...') : tr('로그인')}
        </button>
        <button type="button" className="auth-recover" disabled={busy !== null || wait > 0}
          onClick={() => void sendCode()}>{requestText}</button>
      </>}
    </form>
    <button type="button" className="auth-email-back" disabled={busy !== null} onClick={onBack}>
      {tr('비밀번호로 로그인')}
    </button>
  </div>
}
