import { useId, type ReactNode } from 'react'

// 플래너가 그리는 진입 버튼이다. 이 컴포넌트 자체는 Google 요청이나 계정 선택을 시작하지 않는다.
export function GoogleEntryButton({ disabled, onClick, describedBy }: { disabled?: boolean; onClick?: () => void; describedBy?: string }) {
  return <button type="button" className="btn-secondary google-login-entry" disabled={disabled} aria-describedby={describedBy} onClick={onClick}>Google로 로그인</button>
}

export function UnavailableGoogleLogin({ hint, retry, error = false }: { hint: string; retry?: ReactNode; error?: boolean }) {
  const hintId = useId()
  return <section className="google-auth" aria-label="Google 로그인">
    <GoogleEntryButton disabled describedBy={hintId} />
    <p id={hintId} className={error ? 'error' : 'sub small'} role={error ? 'alert' : 'status'}>{hint}</p>
    {retry}
  </section>
}
