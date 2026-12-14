// 이 파일 한눈에 보기: GoogleLoginEntry.tsx
//
// 로그인 화면에서 설정 확인 중·비활성·오류를 표시해요. GoogleAuth.tsx가 어떤 안내를 보여 줄지 정해요.
// 예를 들어 관리자가 기능을 꺼 둔 경우 단추는 남아 있어도 disabled 때문에 누를 수 없어요.
// 옆의 설명을 읽고 이메일로 로그인할 수 있어요. 네트워크 오류라면 별도로 다시 확인할 기회가 있을 수 있어요.

import { useId, type ReactNode } from 'react'

// 플래너가 그리는 진입 버튼이다. 이 컴포넌트 자체는 Google 요청이나 계정 선택을 시작하지 않는다.
// export는 다른 파일이 이 이름을 가져갈 수 있다는 뜻이에요. disabled?는 호출할 때 생략할 수 있어요.
// type="button"은 버튼을 눌렀다고 이메일 폼까지 제출되는 일을 막아요.
export function GoogleEntryButton({ disabled, onClick, describedBy }: { disabled?: boolean; onClick?: () => void; describedBy?: string }) {
  return <button type="button" className="btn-secondary google-login-entry" disabled={disabled} aria-describedby={describedBy} onClick={onClick}>Google로 로그인</button>
}

export function UnavailableGoogleLogin({ hint, retry, error = false }: { hint: string; retry?: ReactNode; error?: boolean }) {
  // useId가 이번 안내만의 고유한 이름을 만들어요. 버튼의 aria-describedby와 설명의 id가 같으면
  // 화면 읽기 도구도 어느 설명을 함께 읽을지 알 수 있어요. retry는 필요할 때만 넘겨받는 화면 조각이에요.
  const hintId = useId()
  return <section className="google-auth" aria-label="Google 로그인">
    <GoogleEntryButton disabled describedBy={hintId} />
    <p id={hintId} className={error ? 'error' : 'sub small'} role={error ? 'alert' : 'status'}>{hint}</p>
    {retry}
  </section>
}
