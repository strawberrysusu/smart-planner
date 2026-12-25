import { useEffect, useRef, useState } from 'react'
import {
  confirmSocialEmail, exchangeSocialCode, getCurrentUserId, sendSocialCode, socialConfig,
  type ApiResult, type RecoveryChallenge, type SocialConfig, type SocialEnrollment, type User,
} from './api'
import { AuthField } from './AuthField'
import AuthPolicies from './AuthPolicies'
import { EmailCodeFields } from './EmailCodeFields'
import { tr, trRich } from './i18n'
import { isNaverReview, takeSocialCallback, type SocialProvider } from './socialCallback'
import { emailError } from './useAuthErrors'
import { useEmailCode } from './useEmailCode'
import './SocialLogin.css'

type ButtonsProps = {
  disabled: boolean
  onStart: (provider: SocialProvider) => void
}

export function SocialButtons({ disabled, onStart }: ButtonsProps) {
  const [providers, setProviders] = useState<SocialConfig | null>(null)
  useEffect(() => {
    let active = true
    void socialConfig().then(result => {
      if (active && getCurrentUserId() === null && result.ok) setProviders(result.data)
    })
    return () => { active = false }
  }, [])

  const review = providers?.naverReviewOnly === true && isNaverReview()
  const naver = providers?.naver === true && (providers.naverReviewOnly === false || review)
  return <>
    {providers?.kakao === true && <button type="button" className="social-login kakao-login"
      disabled={disabled} onClick={() => onStart('kakao')}>
      <svg width="18" height="18" viewBox="61.5225 16.5225 12.956 12.956" fill="#000" aria-hidden="true">
        <path d="M68.001 16.5225C64.4222 16.5225 61.5225 19.0037 61.5225 22.0641C61.5225 24.0312 62.7219 25.7596 64.5292 26.7423L63.9181 29.2113C63.8954 29.285 63.9132 29.364 63.9619 29.4184C63.9975 29.457 64.0461 29.478 64.0931 29.478C64.1337 29.478 64.1742 29.464 64.2082 29.4341L66.834 27.5144C67.2117 27.5723 67.6007 27.6039 67.9994 27.6039C71.5767 27.6039 74.478 25.1226 74.478 22.0623C74.478 19.002 71.5783 16.5225 68.001 16.5225Z" />
      </svg>
      {tr('카카오 로그인')}
    </button>}
    {naver && <button type="button" className="social-login naver-login"
      disabled={disabled} onClick={() => onStart('naver')}>
      <span className="naver-symbol" aria-hidden="true" />
      {tr('네이버 로그인')}
    </button>}
    {naver && review && <p className="auth-hint">{tr('검수 전에는 등록된 테스터만 네이버로 로그인할 수 있어요.')}</p>}
  </>
}

type FlowProps = {
  onLoggedIn: (user: User) => void
  onRecovery: (challenge: RecoveryChallenge) => void
  onBack: (error?: string) => void
}

function authenticated(result: ApiResult<User>) {
  const user = result.data
  return result.ok && result.status === 200 && user && Number.isSafeInteger(user.id)
    && typeof user.email === 'string' && typeof user.nickname === 'string' ? user : null
}

export function SocialReturnFlow(props: FlowProps) {
  const [enrollment, setEnrollment] = useState<SocialEnrollment | null>(null)
  const handlers = useRef(props)
  useEffect(() => { handlers.current = props })
  useEffect(() => {
    let active = true
    // StrictMode의 첫 번째 임시 마운트에서는 일회용 코드를 사용하지 않는다.
    queueMicrotask(async () => {
      if (!active || getCurrentUserId() !== null) return
      const callback = takeSocialCallback()
      if (!callback || callback === 'cancelled') {
        handlers.current.onBack(tr('로그인을 마치지 못했어요. 다시 시도해 주세요.'))
        return
      }
      const result = await exchangeSocialCode(callback)
      if (!active || getCurrentUserId() !== null) return
      if (result.recovery) return handlers.current.onRecovery(result.recovery)
      if (result.enrollment?.provider === callback.provider) return setEnrollment(result.enrollment)
      const user = authenticated(result)
      if (user) handlers.current.onLoggedIn(user)
      else handlers.current.onBack(result.code === 'ACCOUNT_RECOVERY_CLOSED' || result.status === 429
        ? result.message : tr('로그인을 마치지 못했어요. 다시 시도해 주세요.'))
    })
    return () => { active = false }
  }, [])
  return enrollment
    ? <VerifySocialEmail enrollment={enrollment} {...props} />
    : <p role="status">{tr('확인 중...')}</p>
}

function VerifySocialEmail({ enrollment, onLoggedIn, onBack }: FlowProps & { enrollment: SocialEnrollment }) {
  const [step, setStep] = useState<'email' | 'code'>('email')
  const [confirmedEmail, setConfirmedEmail] = useState('')
  const auth = useEmailCode(step)
  const { form, errors, report, message, setMessage, trimmedEmail, busy, wait } = auth
  const confirmed = confirmedEmail !== '' && confirmedEmail === trimmedEmail
  const { provider, ticket } = enrollment
  const providerName = provider === 'naver' ? tr('네이버') : tr('카카오')
  const active = useRef(false)
  useEffect(() => {
    active.current = true
    return () => { active.current = false }
  }, [])

  async function send() {
    if (auth.locked.current || wait > 0 || getCurrentUserId() !== null) return
    if (report({ email: emailError(trimmedEmail) })) return
    auth.begin('request')
    const result = await sendSocialCode(ticket, trimmedEmail)
    if (!active.current || getCurrentUserId() !== null) return
    const now = auth.finish(result.status)
    if (result.ok && result.status === 200 && typeof result.data?.message === 'string') {
      auth.sent(trimmedEmail, now, tr('인증번호를 보내드렸어요. 10분 안에 입력해 주세요.'))
      setConfirmedEmail('')
      setStep('code')
    } else setMessage(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
  }

  async function confirm() {
    if (getCurrentUserId() !== null || !confirmed || !auth.canVerify()) return
    report()
    auth.begin('verify')
    const result = await confirmSocialEmail(ticket, trimmedEmail, auth.code)
    if (!active.current || getCurrentUserId() !== null) return
    auth.finish()
    const user = authenticated(result)
    if (user) onLoggedIn(user)
    else if (result.status === 400) auth.rejectCode(result.message)
    else setMessage(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
  }

  return <div className="email-login">
    <form ref={form} noValidate aria-busy={busy !== null} onSubmit={event => {
      event.preventDefault()
      void (step === 'code' ? confirm() : send())
    }}>
      {step === 'email' ? <>
        <h2 className="email-login-title">{tr('{0} 계정 연결', providerName)}</h2>
        <p className="email-login-lead">{tr('기존 일정과 할 일을 보려면 펜타스크에 가입한 이메일을 입력하세요. 처음이라면 사용할 이메일을 입력하세요.')}</p>
        <AuthField name="email" label={tr('이메일')} type="email" autoComplete="email" value={auth.email}
          disabled={busy !== null} error={errors.email} onChange={event => auth.changeEmail(event.target.value)} />
        {message && <p className="auth-error" role="alert">{message}</p>}
        <button type="submit" disabled={busy !== null || wait > 0}>{auth.requestText}</button>
        {auth.validRequest && <button type="button" className="auth-recover" disabled={busy !== null}
          onClick={() => { auth.setCode(''); report(); setStep('code') }}>{tr('인증번호 입력으로 돌아가기')}</button>}
      </> : <EmailCodeFields auth={auth} onChangeEmail={() => { setConfirmedEmail(''); setStep('email') }} onResend={send}
        submitLabel={tr('동의하고 연결하기')} submitDisabled={!confirmed} autoFocus>
        <p className="email-login-lead">{tr('등록되지 않은 이메일이면 새 계정이 생겨요. 다른 계정의 일정과 할 일은 옮겨지지 않아요.')}</p>
        <label className="social-confirm-email">
          <input type="checkbox" required checked={confirmed} disabled={busy !== null}
            onChange={event => setConfirmedEmail(event.target.checked ? trimmedEmail : '')} />
          <span>{trRich('{0}에 {1} 로그인을 연결할게요.', <bdi>{trimmedEmail}</bdi>, providerName)}</span>
        </label>
        <AuthPolicies />
      </EmailCodeFields>}
    </form>
    <button type="button" className="auth-email-back" disabled={busy !== null}
      onClick={() => onBack()}>{tr('로그인으로 돌아가기')}</button>
  </div>
}
