import { tr, trRich, trServer } from './i18n'
import AuthPolicies from './AuthPolicies'
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { requestSignupCode, verifySignupCode } from './api'
import { AuthField } from './AuthField'
import { emailError, useAuthErrors } from './useAuthErrors'
import { countLetters } from './letters'
import { useNicknameInput } from './useNicknameInput'
import LocalMailOutbox from './LocalMailOutbox'
import './EmailLogin.css'

type Props = {
  onSignedUp: () => void
  onGoLogin: () => void
}

function passwordError(password: string) {
  if (!password.trim()) return tr('비밀번호를 입력해 주세요.')
  if (countLetters(password) < 8) return tr('비밀번호는 8자 이상이어야 합니다.')
  if (new TextEncoder().encode(password).length > 72) return tr('비밀번호가 너무 깁니다. (영문 72자, 한글 24자 이하)')
}

function SignupForm({ onSignedUp, onGoLogin }: Props) {
  const [step, setStep] = useState<'form' | 'code'>('form')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [passwordConfirm, setPasswordConfirm] = useState('')
  const [code, setCode] = useState('')
  const [savedNickname, setSavedNickname] = useState('')
  const [notice, setNotice] = useState('')
  const [sentEmail, setSentEmail] = useState('')
  const [sentAt, setSentAt] = useState(0)
  const [now, setNow] = useState(() => Date.now())
  const [limitUntil, setLimitUntil] = useState(0)
  const [attempts, setAttempts] = useState(0)
  const [busy, setBusy] = useState<'request' | 'verify' | null>(null)
  const pending = useRef({ email: '', password: '', nickname: '' })
  const locked = useRef(false)
  const nicknameInput = useNicknameInput(savedNickname)
  const { form, errors, report, clear, message, setMessage } = useAuthErrors()

  const trimmedEmail = email.trim()
  const sameEmail = sentEmail !== '' && trimmedEmail.toLowerCase() === sentEmail
  const deadline = Math.max(limitUntil, sameEmail ? sentAt + 60_000 : 0)
  const wait = Math.max(0, Math.ceil((deadline - now) / 1000))
  const expiresAt = sentAt + 600_000
  const expired = sentAt > 0 && now >= expiresAt
  const exhausted = attempts >= 5
  const validRequest = sameEmail && sentAt > 0 && !expired && !exhausted
  const ticking = wait > 0 || (step === 'code' && validRequest)

  useEffect(() => {
    if (!ticking) return
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [ticking])

  useLayoutEffect(() => {
    if (step === 'code') form.current?.querySelector<HTMLInputElement>('input[name="code"]')?.focus()
  }, [step, sentAt, form])

  function showRequestError(result: { status: number; serverText?: string; message: string }, onCodeStep: boolean) {
    const text = result.serverText ?? ''
    if (result.status === 409 || /^(이미 가입된 이메일|이메일)/.test(text)) {
      if (onCodeStep) setStep('form')
      report({ email: result.message })
    } else if (text.startsWith('비밀번호')) {
      if (onCodeStep) setStep('form')
      report({ password: result.message })
    } else if (text.startsWith('닉네임')) {
      if (onCodeStep) setStep('form')
      report({ nickname: result.message })
    } else {
      setMessage(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    }
  }

  async function requestCode(targetEmail: string, targetPassword: string, targetNickname: string, onCodeStep: boolean) {
    if (locked.current) return
    locked.current = true
    setBusy('request')
    const result = await requestSignupCode(targetEmail, targetPassword, targetNickname)
    locked.current = false
    setBusy(null)
    const time = Date.now()
    setNow(time)
    if (result.ok && result.status === 200) {
      setNotice(result.data?.message ? trServer(result.data.message) : tr('인증번호를 보내드렸어요. 10분 안에 입력해 주세요.'))
      setAttempts(0)
      setSentAt(time)
      setSentEmail(targetEmail.trim().toLowerCase())
      setLimitUntil(0)
      setCode('')
      report({})
      setStep('code')
      return
    }
    if (result.status === 429) setLimitUntil(time + 60_000)
    showRequestError(result, onCodeStep)
  }

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    if (locked.current || busy !== null) return
    if (step === 'code') {
      await verify()
      return
    }
    const nickname = nicknameInput.read()
    if (nickname === null) return
    if (report({
      email: emailError(email),
      password: passwordError(password),
      passwordConfirm: !passwordConfirm ? tr('위와 같은 비밀번호를 한 번 더 입력해 주세요.')
        : password !== passwordConfirm ? tr('비밀번호 확인이 일치하지 않습니다.') : undefined,
      nickname: !nickname.trim() ? tr('닉네임을 입력해 주세요.')
        : !/[\p{L}\p{Nd}]/u.test(nickname) ? tr('닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.') : undefined,
    })) return
    setSavedNickname(nickname)
    pending.current = { email: email.trim(), password, nickname }
    await requestCode(email, password, nickname, false)
  }

  async function resend() {
    if (locked.current || wait > 0) return
    report({})
    await requestCode(pending.current.email, pending.current.password, pending.current.nickname, true)
  }

  async function verify() {
    if (locked.current || !validRequest) return
    if (Date.now() >= expiresAt) {
      setNow(Date.now())
      return
    }
    if (!/^\d{6}$/.test(code)) {
      report({ code: tr('인증번호는 숫자 6자리로 입력해 주세요.') })
      return
    }
    locked.current = true
    setBusy('verify')
    const result = await verifySignupCode(sentEmail, code)
    locked.current = false
    setBusy(null)
    setNow(Date.now())
    if (result.ok && result.status === 201 && result.data !== null) {
      onSignedUp()
      return
    }
    if (result.status === 409) {
      setStep('form')
      report({ email: result.message })
      return
    }
    if (result.status === 400) {
      if ((result.serverText ?? '').startsWith('이메일')) {
        setStep('form')
        report({ email: result.message })
      } else {
        setAttempts(count => count + 1)
        report({ code: result.message })
      }
      return
    }
    setMessage(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
  }

  const requestText = busy === 'request'
    ? tr('요청 중…')
    : wait > 0
      ? tr('{0}초 후 다시 요청', wait)
      : step === 'code' ? tr('인증번호 다시 받기') : tr('인증번호 받기')

  return (
    <main className="card auth-card">
      <h1>{tr('회원가입')}</h1>
      <form ref={form} onSubmit={submit} noValidate aria-busy={busy !== null}>
        {step === 'form' ? <>
          <p className="email-login-lead">{tr('입력한 이메일로 6자리 인증번호를 보내드려요.')}</p>
          <AuthField name="email" label={tr('이메일')} type="email" autoComplete="username"
            value={email} onChange={event => { setEmail(event.target.value); clear('email'); setNow(Date.now()) }}
            error={errors.email} disabled={busy !== null} />
          <AuthField name="password" label={tr('비밀번호')} type="password" autoComplete="new-password"
            hint={tr('8자 이상, 연속된 숫자나 쉬운 단어는 피하세요.')}
            value={password} onChange={event => { setPassword(event.target.value); clear('password') }}
            error={errors.password} disabled={busy !== null} />
          <AuthField name="passwordConfirm" label={tr('비밀번호 확인')} type="password" autoComplete="new-password"
            value={passwordConfirm} onChange={event => { setPasswordConfirm(event.target.value); clear('passwordConfirm') }}
            error={errors.passwordConfirm} disabled={busy !== null} />
          <AuthField name="nickname" label={tr('닉네임')} hint={tr('20자 이하')} {...nicknameInput.props}
            onChange={() => clear('nickname')} error={errors.nickname} disabled={busy !== null} />
          {message && <p className="auth-error" role="alert">{message}</p>}
          <AuthPolicies />
          <button type="submit" disabled={busy !== null || wait > 0}>
            {wait > 0 ? requestText : busy === 'request' ? tr('가입하는 중...') : tr('가입하기')}
          </button>
        </> : <>
          <h2 className="email-login-title">{tr('인증번호 입력')}</h2>
          <div className="email-login-address">
            <strong><bdi>{trimmedEmail}</bdi></strong>
            <button type="button" disabled={busy !== null}
              onClick={() => { setCode(''); report({}); setNow(Date.now()); setStep('form') }}>{tr('이메일 변경')}</button>
          </div>
          <p className="email-login-status" role="status">
            {tr('{0} 메일이 보이지 않으면 스팸함도 확인하세요.', notice)}
          </p>
          <AuthField name="code" label={tr('인증번호')} type="text" inputMode="numeric" autoComplete="one-time-code"
            autoCapitalize="none" spellCheck={false} maxLength={6} value={code} disabled={busy !== null}
            error={errors.code} hint={tr('숫자 6자리 · 10분간 유효 · 최대 5회 시도')}
            onChange={event => {
              setCode(event.target.value.replace(/[^0-9]/g, '').slice(0, 6))
              clear('code')
            }} />
          {exhausted && <p className="auth-error" role="alert">{tr('5회 시도했어요. 새 인증번호를 요청해 주세요.')}</p>}
          {!exhausted && expired && <p className="auth-error" role="alert">{tr('인증번호가 만료됐어요. 새 번호를 요청해 주세요.')}</p>}
          <LocalMailOutbox key={sentAt} kind="signup" email={sentEmail} onUseCode={value => { setCode(value); clear('code') }} />
          {message && <p className="auth-error" role="alert">{message}</p>}
          <button type="submit" disabled={busy !== null || !validRequest}>
            {busy === 'verify' ? tr('확인 중...') : tr('가입하기')}
          </button>
          <button type="button" className="auth-recover" disabled={busy !== null || wait > 0}
            onClick={() => void resend()}>{requestText}</button>
        </>}
      </form>
      {step === 'form' && <button type="button" className="link auth-switch" aria-label={tr('이미 가입했으면 로그인')} disabled={busy !== null} onClick={onGoLogin}>
        {trRich('이미 가입했으면 {0}', <strong key="login">{tr('로그인')}</strong>)}
      </button>}
    </main>
  )
}

export default SignupForm
