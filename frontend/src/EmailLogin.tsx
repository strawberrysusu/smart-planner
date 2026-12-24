import { tr, trServer } from './i18n'
import { useEffect, useState } from 'react'
import { AuthField } from './AuthField'
import { emailLoginConfig, requestEmailLoginCode, verifyEmailLoginCode, type RecoveryChallenge, type User } from './api'
import { emailError } from './useAuthErrors'
import RememberMe from './RememberMe'
import { EmailCodeFields } from './EmailCodeFields'
import { useEmailCode } from './useEmailCode'
import './EmailLogin.css'

type Props = {
  initialEmail: string
  rememberMe: boolean
  onRememberMeChange: (checked: boolean) => void
  onLoggedIn: (user: User) => void
  onRecovery: (challenge: RecoveryChallenge) => void
  onBack: () => void
}

type Step = 'checking' | 'retry' | 'unavailable' | 'email' | 'code'

export default function EmailLogin({ initialEmail, rememberMe, onRememberMeChange, onLoggedIn, onRecovery, onBack }: Props) {
  const [step, setStep] = useState<Step>('checking')
  const auth = useEmailCode(step, initialEmail)
  const { form, errors, report, message, setMessage, email, trimmedEmail, notice, setNotice,
    busy, locked, wait, validRequest, requestText, setNow } = auth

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
  }, [step, setMessage, setNow, setNotice])

  function handleError(result: { status: number; message: string }, field: 'email' | 'code') {
    if (result.status === 503) {
      setNotice(result.message)
      setStep('unavailable')
    } else if (result.status === 400) {
      if (field === 'email') report({ email: result.message })
      else auth.rejectCode(result.message)
    } else {
      setMessage(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    }
  }

  async function sendCode() {
    if (locked.current || wait > 0) return
    if (report({ email: emailError(trimmedEmail) })) return
    auth.begin('request')
    const result = await requestEmailLoginCode(trimmedEmail)
    const time = auth.finish(result.status)
    if (result.ok && result.status === 200 && typeof result.data?.message === 'string') {
      auth.sent(trimmedEmail, time, trServer(result.data.message))
      setStep('code')
      return
    }
    handleError(result, 'email')
  }

  async function verify() {
    if (!auth.canVerify()) return
    report({})
    auth.begin('verify')
    const result = await verifyEmailLoginCode(trimmedEmail, auth.code, rememberMe)
    auth.finish()
    if (result.recovery) return onRecovery(result.recovery)
    if (result.ok && result.status === 200 && result.data !== null) {
      onLoggedIn(result.data)
      return
    }
    handleError(result, 'code')
  }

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
          onChange={event => auth.changeEmail(event.target.value)} />
        <RememberMe checked={rememberMe} onChange={onRememberMeChange} disabled={busy !== null} />
        {message && <p className="auth-error" role="alert">{message}</p>}
        <button type="submit" disabled={busy !== null || wait > 0}>{requestText}</button>
        {validRequest && <button type="button" className="auth-recover" disabled={busy !== null}
          onClick={() => { auth.setCode(''); report({}); setStep('code') }}>{tr('인증번호 입력으로 돌아가기')}</button>}
      </> : <EmailCodeFields auth={auth} onChangeEmail={() => setStep('email')} onResend={sendCode}
        submitLabel={tr('로그인')} autoFocus>
        <RememberMe checked={rememberMe} onChange={onRememberMeChange} disabled={busy !== null} />
      </EmailCodeFields>}
    </form>
    <button type="button" className="auth-email-back" disabled={busy !== null} onClick={onBack}>
      {tr('비밀번호로 로그인')}
    </button>
  </div>
}
