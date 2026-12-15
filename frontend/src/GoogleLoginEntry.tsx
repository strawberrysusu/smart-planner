import { tr } from './i18n'
import type { ReactNode } from 'react'

export function GoogleLoginSlot({ children }: { children: ReactNode }) {
  return <div className="google-login-slot" style={{ display: 'flex', alignItems: 'center', justifyContent: 'center', minHeight: 44 }}>
    {children}
  </div>
}

export function UnavailableGoogleLogin({ hint, retry, error = false }: { hint: string; retry?: ReactNode; error?: boolean }) {
  return <section className="google-auth google-login" aria-label={tr('Google 로그인')}>
    {error ? <p className="error" role="alert">{hint}</p> : <>
      <GoogleLoginSlot><span className="sub small" role="status">{hint}</span></GoogleLoginSlot>
      <GoogleLoginHelp />
    </>}
    {retry}
  </section>
}

export function GoogleLoginHelp({ refresh }: { refresh?: () => void }) {
  return <details className="google-login-help sub small">
    <summary style={{ paddingBlock: 8 }}>{tr('Google 로그인 도움말')}</summary>
    <p>{tr('계정 선택 창이 열리지 않으면 이 사이트의 팝업 차단을 해제한 뒤 Google 버튼을 다시 눌러 주세요.')}</p>
    {refresh && <button type="button" className="btn-secondary" onClick={refresh}>{tr('버튼 새로 불러오기')}</button>}
    <p>{tr('가입할 때 쓴 이메일과 달라도 아직 등록하지 않은 Google 계정은 기존 아이디에 연결할 수 있어요. 새 계정은 직접 선택해야 만들어져요.')}</p>
    <p>{tr('별도 계정은 프로필 → 기존 일정이 안 보이나요? → 다른 아이디와 연동하기를 선택하세요.')}</p>
  </details>
}
