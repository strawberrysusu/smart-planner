import type { ReactNode } from 'react'
import { AuthField } from './AuthField'
import { tr } from './i18n'
import type { useEmailCode } from './useEmailCode'

type Props = {
  auth: ReturnType<typeof useEmailCode>
  onChangeEmail: () => void
  onResend: () => Promise<void>
  submitLabel: string
  submitDisabled?: boolean
  autoFocus?: boolean
  children?: ReactNode
}

export function EmailCodeFields({ auth, onChangeEmail, onResend, submitLabel, submitDisabled, autoFocus, children }: Props) {
  const { trimmedEmail, busy, setCode, report, setNow, notice, code, errors, clear,
    exhausted, expired, message, validRequest, wait, requestText } = auth
  return <>
    <h2 className="email-login-title">{tr('인증번호 입력')}</h2>
    <div className="email-login-address">
      <strong><bdi>{trimmedEmail}</bdi></strong>
      <button type="button" disabled={busy !== null}
        onClick={() => { setCode(''); report({}); setNow(Date.now()); onChangeEmail() }}>{tr('이메일 변경')}</button>
    </div>
    <p className="email-login-status" role="status">
      {tr('{0} 메일이 보이지 않으면 스팸함도 확인하세요.', notice)}
    </p>
    <AuthField name="code" label={tr('인증번호')} type="text" inputMode="numeric" autoComplete="one-time-code"
      autoCapitalize="none" spellCheck={false} maxLength={6} autoFocus={autoFocus} value={code} disabled={busy !== null}
      error={errors.code} hint={tr('숫자 6자리 · 10분간 유효 · 최대 5회 시도')}
      onChange={event => {
        setCode(event.target.value.replace(/[^0-9]/g, '').slice(0, 6))
        clear('code')
      }} />
    {exhausted && <p className="auth-error" role="alert">{tr('5회 시도했어요. 새 인증번호를 요청해 주세요.')}</p>}
    {!exhausted && expired && <p className="auth-error" role="alert">{tr('인증번호가 만료됐어요. 새 번호를 요청해 주세요.')}</p>}
    {children}
    {message && <p className="auth-error" role="alert">{message}</p>}
    <button type="submit" disabled={busy !== null || !validRequest || submitDisabled}>
      {busy === 'verify' ? tr('확인 중...') : submitLabel}
    </button>
    <button type="button" className="auth-recover" disabled={busy !== null || wait > 0}
      onClick={() => void onResend()}>{requestText}</button>
  </>
}
