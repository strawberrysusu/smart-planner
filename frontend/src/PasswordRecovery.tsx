import { tr, trServer } from './i18n'
import { useEffect, useLayoutEffect, useRef, useState, type KeyboardEvent } from 'react'
import { createPortal } from 'react-dom'
import { api } from './api'
import { emailError } from './useAuthErrors'
import './PasswordRecovery.css'

type Props = { initialEmail: string; onClose: () => void; onEmailLogin: (email: string) => void }
type Step = 'loading' | 'retry' | 'help' | 'email' | 'reset' | 'done'
type Field = 'email' | 'code' | 'newPassword' | 'repeat'
type Errors = Partial<Record<Field, string>>
const base = '/api/auth/password-reset'
const labels = { email: '이메일', code: '인증번호', newPassword: '새 비밀번호', repeat: '새 비밀번호 확인' }
const emptySecrets = { code: '', newPassword: '', repeat: '' }

export default function PasswordRecovery({ initialEmail, onClose, onEmailLogin }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const heading = useRef<HTMLHeadingElement>(null)
  const locked = useRef(false)
  const focusError = useRef(false)
  const [step, setStep] = useState<Step>('loading')
  const [values, setValues] = useState({ email: initialEmail.trim(), ...emptySecrets })
  const [visible, setVisible] = useState({ newPassword: false, repeat: false })
  const [errors, setErrors] = useState<Errors>({})
  const [notice, setNotice] = useState('')
  const [failure, setFailure] = useState('')
  const [busy, setBusy] = useState<'request' | 'confirm' | null>(null)
  const [attempts, setAttempts] = useState(0)
  const [sentAt, setSentAt] = useState(0)
  const [now, setNow] = useState(Date.now)
  const [limitUntil, setLimitUntil] = useState(0)
  const [sentEmail, setSentEmail] = useState('')
  const email = values.email.trim()
  const sameEmail = sentEmail !== '' && email.toLowerCase() === sentEmail
  const deadline = Math.max(limitUntil, sameEmail ? sentAt + 60_000 : 0)
  const wait = Math.max(0, Math.ceil((deadline - now) / 1000))
  const expiresAt = sentAt + 600_000
  const expired = now >= expiresAt
  const exhausted = attempts >= 5
  const validRequest = sameEmail && !expired && !exhausted
  const ticking = wait > 0 || ((step === 'email' || step === 'reset') && validRequest)

  useLayoutEffect(() => {
    const opener = document.activeElement as HTMLElement | null
    const node = dialog.current!
    node.showModal()
    return () => {
      node.close()
      opener?.focus({ preventScroll: true })
    }
  }, [])

  useEffect(() => {
    if (step !== 'loading') return
    let active = true
    api<{ enabled: boolean; message: string }>('GET', `${base}/config`).then(result => {
      if (!active) return
      if (result.status === 503 || (result.ok && result.data?.enabled === false)) {
        setNotice(result.data?.message ? trServer(result.data.message) : result.message)
        setStep('help')
      } else if (result.ok && result.data?.enabled === true) {
        setStep('email')
      } else {
        setFailure(result.message || tr('복구 설정을 확인할 수 없어요.'))
        setStep('retry')
      }
    })
    return () => { active = false }
  }, [step])

  useEffect(() => {
    if (!ticking) return
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [ticking])

  useLayoutEffect(() => {
    const input = dialog.current?.querySelector<HTMLInputElement>('input:not([type="hidden"])')
    ;(input ?? heading.current)?.focus()
  }, [step, sentAt])

  useLayoutEffect(() => {
    if (!focusError.current) return
    focusError.current = false
    dialog.current?.querySelector<HTMLInputElement>('input[aria-invalid="true"]')?.focus()
  }, [errors])

  function handleKey(event: KeyboardEvent<HTMLDialogElement>) {
    if (event.key === 'Escape') {
      event.preventDefault()
      onClose()
    }
    if (event.key !== 'Tab') return
    const items = event.currentTarget.querySelectorAll<HTMLElement>('button:not([disabled]), input:not([disabled]):not([type="hidden"])')
    const first = items[0]
    const last = items[items.length - 1]
    if (event.target === (event.shiftKey ? first : last) || event.target === heading.current) {
      event.preventDefault()
      ;(event.shiftKey ? last : first)?.focus()
    }
  }

  function clearSecrets() {
    setValues({ email, ...emptySecrets })
    setVisible({ newPassword: false, repeat: false })
    setErrors({})
    setFailure('')
  }

  function resumeReset() {
    const time = Date.now()
    setNow(time)
    if (locked.current || !validRequest || time >= expiresAt) return
    clearSecrets()
    setStep('reset')
  }

  async function submit(action: 'request' | 'confirm') {
    const request = action === 'request'
    if (locked.current || (request ? wait > 0 : !validRequest)) return
    const { code, newPassword, repeat } = values
    const issues: Errors = {}
    if (request) {
      issues.email = emailError(email)
    } else {
      if (Date.now() >= expiresAt) {
        setNow(Date.now())
        return
      }
      if (!/^\d{6}$/.test(code)) issues.code = tr('인증번호는 숫자 6자리로 입력해 주세요.')
      if (!newPassword.trim() || [...newPassword].length < 8) issues.newPassword = tr('새 비밀번호를 8자 이상 입력해 주세요.')
      else if (new TextEncoder().encode(newPassword).length > 72) issues.newPassword = tr('72바이트 이하로 입력해 주세요. 한글은 최대 24자예요.')
      if (!repeat || repeat !== newPassword) issues.repeat = tr('새 비밀번호와 똑같이 입력해 주세요.')
    }
    setFailure('')
    focusError.current = Object.values(issues).some(Boolean)
    setErrors(issues)
    if (focusError.current) return
    locked.current = true
    setBusy(action)
    const result = await api<{ message: string }>('POST', `${base}/${action}`, request ? { email } : { email, code, newPassword })
    locked.current = false
    setBusy(null)
    const time = Date.now()
    setNow(time)
    if (result.ok && result.status === 200 && typeof result.data?.message === 'string') {
      const text = result.data.message
      if (request) {
        setNotice(trServer(text))
        setAttempts(0)
        setSentAt(time)
        setSentEmail(email.toLowerCase())
        setValues({ ...values, email, code: '' })
        setStep('reset')
      } else {
        clearSecrets()
        setNotice(text.includes('로그인') ? trServer(text) : tr('{0} 새 비밀번호로 다시 로그인해 주세요.', trServer(text)))
        setStep('done')
      }
    } else if (result.status === 503) {
      clearSecrets()
      setNotice(result.message)
      setStep('help')
    } else if (result.status === 400) {
      focusError.current = !(request && step === 'reset')
      if (request && step === 'reset') setFailure(result.message)
      else if (request) setErrors({ email: result.message })
      else if (/비밀번호/.test(result.serverText ?? '') && !/인증/.test(result.serverText ?? '')) setErrors({ newPassword: result.message })
      else {
        setAttempts(attempts + 1)
        setErrors({ code: result.message })
      }
    } else {
      if (result.status === 429 && request) setLimitUntil(time + 60_000)
      setFailure(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
    }
  }

  function field(name: Field, hint?: string) {
    const secret = name === 'newPassword' || name === 'repeat'
    const id = `recovery-${name}`
    const error = errors[name]
    const toggle = secret && visible[name] ? tr('숨기기') : tr('보기')
    return <div className="recovery-field">
      <label htmlFor={id}>{tr(labels[name])}</label>
      <div className="recovery-control">
        <input id={id} name={name} required readOnly={!!busy} value={values[name]}
          type={secret && !visible[name] ? 'password' : name === 'email' ? 'email' : 'text'}
          autoComplete={secret ? 'new-password' : name === 'code' ? 'one-time-code' : 'email'}
          inputMode={name === 'code' ? 'numeric' : undefined} spellCheck={false} autoCapitalize="none"
          aria-invalid={error ? true : undefined}
          aria-describedby={[error && `${id}-error`, hint && `${id}-hint`].filter(Boolean).join(' ') || undefined}
          onChange={event => {
            setValues({ ...values, [name]: event.target.value })
            setErrors({ ...errors, [name]: undefined, ...(name === 'newPassword' && { repeat: undefined }) })
            setFailure('')
            if (name === 'email') setNow(Date.now())
          }} />
        {secret && <button type="button" aria-label={visible[name] ? tr('{0} 숨기기', tr(labels[name])) : tr('{0} 보기', tr(labels[name]))} aria-controls={id}
          onClick={() => setVisible({ ...visible, [name]: !visible[name] })}>{toggle}</button>}
      </div>
      {error && <p id={`${id}-error`} role="alert">{error}</p>}
      {hint && <p id={`${id}-hint`} className="recovery-hint">{hint}</p>}
    </div>
  }

  const requestText = busy === 'request' ? tr('요청 중…') : wait ? tr('{0}초 후 다시 요청', wait) : step === 'reset' ? tr('인증번호 다시 받기') : tr('인증번호 받기')
  const recoverAccount = (
    <div className="recovery-hint">
      <p>{tr('탈퇴 신청 중에는 비밀번호 재설정 메일이 오지 않아요. 신청 후 15일 안에 이메일 인증번호로 로그인해 탈퇴를 취소할 수 있어요.')}</p>
      <button type="button" className="recovery-login" disabled={!!busy} onClick={() => onEmailLogin(email)}>
        {tr('이메일 인증번호로 로그인')}
      </button>
    </div>
  )
  return createPortal(
    <dialog ref={dialog} className="password-recovery" aria-labelledby="recovery-title" aria-modal="true"
      onKeyDown={handleKey} onCancel={event => { event.preventDefault(); onClose() }}>
      <header>
        <h2 ref={heading} id="recovery-title" tabIndex={-1}>{step === 'done' ? tr('비밀번호 변경 완료') : tr('비밀번호 재설정')}</h2>
        <button type="button" aria-label={tr('닫기')} onClick={onClose}>×</button>
      </header>
      {step === 'loading' && <p role="status">{tr('복구 방법을 확인하고 있어요.')}</p>}
      {step === 'retry' && <>
        <p role="alert">{failure}</p>
        <button className="recovery-main" onClick={() => { setFailure(''); setStep('loading') }}>{tr('다시 확인하기')}</button>
      </>}
      {step === 'help' && <>
        <p role="status">{notice || tr('현재 이메일로 비밀번호를 재설정할 수 없어요.')}</p>
        <ul>
          <li>{tr('기기의 암호 관리 앱이나 브라우저의 저장된 비밀번호에서 이 사이트를 찾아보세요.')}</li>
          <li>{tr('다른 기기에 로그인되어 있다면 설정에서 계정 이메일을 확인하세요. 현재 비밀번호를 알면 설정의 비밀번호 메뉴에서 변경할 수 있어요.')}</li>
          <li>{tr('Google 전용 계정이라면 로그인 화면에서 가입할 때 사용한 Google 계정으로 로그인하세요.')}</li>
        </ul>
      </>}
      {step === 'done' && <p role="status">{notice}</p>}
      {(step === 'help' || step === 'done') && <button className="recovery-main" onClick={onClose}>{tr('로그인으로 돌아가기')}</button>}
      {(step === 'email' || step === 'reset') && <form noValidate aria-busy={!!busy} onSubmit={event => {
        event.preventDefault()
        event.stopPropagation()
        void submit(step === 'email' ? 'request' : 'confirm')
      }}>
        {step === 'email' ? <>
          <p>{tr('가입할 때 사용한 이메일을 입력해 주세요.')}</p>
          {field('email')}
          {validRequest && <button className="recovery-resend" type="button" disabled={!!busy} onClick={resumeReset}>{tr('인증번호 입력으로 돌아가기')}</button>}
          {recoverAccount}
        </> : <>
          <div className="recovery-address">
            <strong>{email}</strong>
            <button type="button" disabled={!!busy} onClick={() => { clearSecrets(); setStep('email') }}>{tr('이메일 변경')}</button>
          </div>
          <input type="hidden" name="email" autoComplete="username" value={email} />
          <p role="status">{tr('{0} 메일이 보이지 않으면 스팸함도 확인하세요.', notice)}</p>
          {recoverAccount}
          {field('code', tr('숫자 6자리 · 10분간 유효 · 최대 5회 시도'))}
          {exhausted && <p role="alert">{tr('5회 시도했어요. 새 인증번호를 요청해 주세요.')}</p>}
          {!exhausted && expired && <p role="alert">{tr('인증번호가 만료됐어요. 새 번호를 요청해 주세요.')}</p>}
          <button className="recovery-resend" type="button" disabled={!!busy || wait > 0} onClick={() => void submit('request')}>{requestText}</button>
          {field('newPassword', tr('8자 이상, 연속되거나 반복되는 쉬운 비밀번호는 피하세요.'))}
          {field('repeat')}
        </>}
        {failure && <p role="alert">{failure}</p>}
        <button className="recovery-main" type="submit" disabled={!!busy || (step === 'email' ? wait > 0 : !validRequest)}>
          {step === 'email' ? requestText : busy === 'confirm' ? tr('변경 중…') : tr('비밀번호 변경')}
        </button>
      </form>}
    </dialog>, document.body,
  )
}
