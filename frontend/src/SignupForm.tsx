import { tr, trRich, trServer } from './i18n'
import AuthPolicies from './AuthPolicies'
import { useRef, useState } from 'react'
import { requestSignupCode, verifySignupCode } from './api'
import { AuthField } from './AuthField'
import { emailError } from './useAuthErrors'
import { countLetters } from './letters'
import { useNicknameInput } from './useNicknameInput'
import { EmailCodeFields } from './EmailCodeFields'
import { useEmailCode } from './useEmailCode'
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
  const [password, setPassword] = useState('')
  const [passwordConfirm, setPasswordConfirm] = useState('')
  const [savedNickname, setSavedNickname] = useState('')
  const pending = useRef({ email: '', password: '', nickname: '' })
  const nicknameInput = useNicknameInput(savedNickname)
  const auth = useEmailCode(step)
  const { form, errors, report, clear, message, setMessage, email, busy, locked, wait, requestText } = auth

  async function requestCode(targetEmail: string, targetPassword: string, targetNickname: string) {
    if (locked.current) return
    auth.begin('request')
    const result = await requestSignupCode(targetEmail, targetPassword, targetNickname)
    const time = auth.finish(result.status)
    if (result.ok && result.status === 200) {
      auth.sent(targetEmail, time, result.data?.message ? trServer(result.data.message) : tr('인증번호를 보내드렸어요. 10분 안에 입력해 주세요.'))
      report({})
      setStep('code')
      return
    }
    const text = result.serverText ?? ''
    const field = result.status === 409 || /^(이미 가입된 이메일|이메일)/.test(text) ? 'email'
      : text.startsWith('비밀번호') ? 'password' : text.startsWith('닉네임') ? 'nickname' : null
    if (field) {
      setStep('form')
      report({ [field]: result.message })
    } else {
      setMessage(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    }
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
    await requestCode(email, password, nickname)
  }

  async function resend() {
    if (locked.current || wait > 0) return
    report({})
    await requestCode(pending.current.email, pending.current.password, pending.current.nickname)
  }

  async function verify() {
    if (!auth.canVerify()) return
    auth.begin('verify')
    const result = await verifySignupCode(auth.sentEmail, auth.code)
    auth.finish()
    if (result.ok && result.status === 201 && result.data !== null) {
      onSignedUp()
      return
    }
    if (result.status === 409 || (result.status === 400 && result.serverText?.startsWith('이메일'))) {
      setStep('form')
      report({ email: result.message })
    } else if (result.status === 400) {
      auth.rejectCode(result.message)
    } else {
      setMessage(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    }
  }

  return (
    <main className="card auth-card">
      <h1>{tr('회원가입')}</h1>
      <form ref={form} onSubmit={submit} noValidate aria-busy={busy !== null}>
        {step === 'form' ? <>
          <p className="email-login-lead">{tr('입력한 이메일로 6자리 인증번호를 보내드려요.')}</p>
          <AuthField name="email" label={tr('이메일')} type="email" autoComplete="username"
            value={email} onChange={event => auth.changeEmail(event.target.value)}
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
        </> : <EmailCodeFields auth={auth} onChangeEmail={() => setStep('form')} onResend={resend}
          submitLabel={tr('가입하기')} />}
      </form>
      {step === 'form' && <button type="button" className="link auth-switch" aria-label={tr('이미 가입했으면 로그인')} disabled={busy !== null} onClick={onGoLogin}>
        {trRich('이미 가입했으면 {0}', <strong key="login">{tr('로그인')}</strong>)}
      </button>}
    </main>
  )
}

export default SignupForm
