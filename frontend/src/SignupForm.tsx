import { tr, trRich } from './i18n'
import AuthPolicies from './AuthPolicies'
import { useState } from 'react'
import { api, type User } from './api'
import { AuthField } from './AuthField'
import { emailError, useAuthErrors } from './useAuthErrors'
import { countLetters } from './letters'
import { useNicknameInput } from './useNicknameInput'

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
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [passwordConfirm, setPasswordConfirm] = useState('')
  const nicknameInput = useNicknameInput()
  const { form, errors, report, clear, message, setMessage } = useAuthErrors()
  const [sending, setSending] = useState(false)

  async function submit(event: { preventDefault: () => void }) {
    event.preventDefault()
    const nickname = nicknameInput.read()
    if (nickname === null || sending) return
    if (report({
      email: emailError(email),
      password: passwordError(password),
      passwordConfirm: !passwordConfirm ? tr('위와 같은 비밀번호를 한 번 더 입력해 주세요.')
        : password !== passwordConfirm ? tr('비밀번호 확인이 일치하지 않습니다.') : undefined,
      nickname: !nickname.trim() ? tr('닉네임을 입력해 주세요.')
        : !/[\p{L}\p{Nd}]/u.test(nickname) ? tr('닉네임에는 글자나 숫자가 하나 이상 있어야 합니다.') : undefined,
    })) return
    setSending(true)
    const result = await api<User>('POST', '/api/auth/signup', { email: email.trim(), password, nickname })
    setSending(false)
    if (result.ok && result.data !== null) {
      onSignedUp()
    } else if (/^(이미 가입된 이메일|이메일)/.test(result.serverText ?? '')) {
      report({ email: result.message })
    } else if (result.serverText?.startsWith('비밀번호')) {
      report({ password: result.message })
    } else if (result.serverText?.startsWith('닉네임')) {
      report({ nickname: result.message })
    } else {
      setMessage(result.message)
    }
  }

  return (
    <main className="card auth-card">
      <h1>{tr('회원가입')}</h1>
      <form ref={form} onSubmit={submit} noValidate>
        <AuthField name="email" label={tr('이메일')} type="email" autoComplete="username"
          value={email} onChange={event => { setEmail(event.target.value); clear('email') }}
          error={errors.email} disabled={sending} />
        <AuthField name="password" label={tr('비밀번호')} type="password" autoComplete="new-password"
          hint={tr('8자 이상, 연속된 숫자나 쉬운 단어는 피하세요.')}
          value={password} onChange={event => { setPassword(event.target.value); clear('password') }}
          error={errors.password} disabled={sending} />
        <AuthField name="passwordConfirm" label={tr('비밀번호 확인')} type="password" autoComplete="new-password"
          value={passwordConfirm} onChange={event => { setPasswordConfirm(event.target.value); clear('passwordConfirm') }}
          error={errors.passwordConfirm} disabled={sending} />
        <AuthField name="nickname" label={tr('닉네임')} hint={tr('20자 이하')} {...nicknameInput.props}
          onChange={() => clear('nickname')} error={errors.nickname} disabled={sending} />
        {message && <p className="auth-error" role="alert">{message}</p>}
        <AuthPolicies />
        <button type="submit" disabled={sending}>
          {sending ? tr('가입하는 중...') : tr('가입하기')}
        </button>
      </form>
      <button type="button" className="link auth-switch" aria-label={tr('이미 가입했으면 로그인')} disabled={sending} onClick={onGoLogin}>
        {trRich('이미 가입했으면 {0}', <strong key="login">{tr('로그인')}</strong>)}
      </button>
    </main>
  )
}

export default SignupForm
