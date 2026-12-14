// 이 파일 한눈에 보기: LoginForm.tsx
//
// 로그인 화면에서 입력 → 확인 중 → 성공하면 다음 화면, 실패하면 안내문까지 따라가요.
// App.tsx에서 <LoginForm ... />을 찾아보세요. 부모가 건넨 값과 함수를 여기서는 props라고 해요.
// 이메일 로그인은 submit → api.ts의 login → POST /api/auth/login → AuthController.login으로 가요.
// Google은 별도의 GoogleAuth가 받아요. '이 기기에서 로그인 유지' 선택은 두 방식에 모두 쓰여요.
// 화면에 보이는 문자열은 이 파일에서 찾을 수 있어요. 브라우저 탭에 표시되는 제목은 frontend/index.html에 있어요.

import { useRef, useState } from 'react'
import GoogleAuth, { type GoogleLoginState } from './GoogleAuth'
import { UnavailableGoogleLogin } from './GoogleLoginEntry'
import { getCurrentUserId, login, type User } from './api'

// onLoggedIn은 회원 정보와 로그인 방식을 전달해요. 회원 정보만 받는 함수도 그대로 쓸 수 있어요.
// onGoSignup은 괄호가 비어 있어서 넘겨줄 값도 없어요. 여기서는 타입만 적고 실제 동작은 App이 정해요.
type Props = {
  notice: string // 폼 위에 보여 줄 안내 문장 (없으면 빈 글자)
  onLoggedIn: (user: User, method?: 'google' | 'email') => void // 로그인에 성공하면 부른다
  onGoSignup: () => void // "회원가입" 을 누르면 부른다
}

function LoginForm({ notice, onLoggedIn, onGoSignup }: Props) {
  // 이메일을 입력할 때마다 아래 input의 onChange가 setEmail을 호출해요. React가 새 email로 input의 value를 다시 그려요.
  // useState('')의 따옴표 안에는 아무 글자도 없어요. 체크 상자의 true는 처음부터 선택돼 있다는 뜻이에요.
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [rememberMe, setRememberMe] = useState(true)
  const [error, setError] = useState('')
  // 서버 답을 기다리는 동안 true. 버튼을 두 번 누르지 못하게 한다
  const [sending, setSending] = useState(false)

  const [googleState, setGoogleState] = useState<GoogleLoginState>('idle')
  const [focusEmail, setFocusEmail] = useState(false)
  const loginLock = useRef(false)
  const confirming = googleState === 'confirm' || googleState === 'confirming'
  const busy = sending || googleState !== 'idle'

  function onLoginState(state: GoogleLoginState, focus?: 'email') {
    if (state === 'sending' && loginLock.current) return false
    loginLock.current = state !== 'idle'
    setFocusEmail(focus === 'email')
    if (state === 'confirm') {
      setPassword('')
      setError('')
    }
    setGoogleState(state)
    return true
  }

  async function submit(event: { preventDefault: () => void }) {
    // 폼의 기본 동작(페이지를 새로 여는 것)을 막는다
    event.preventDefault()
    if (busy || loginLock.current || getCurrentUserId() !== null) return

    loginLock.current = true
    setSending(true)
    setError('')
    // 서버 답이 돌아올 때까지 이 함수의 다음 줄을 기다려요. 다른 화면 동작은 계속돼요.
    // 결과 예시 ① 성공하면 result.data에 회원 정보가 있어요. ② 비밀번호가 틀리면 401과 함께 온 문장을 보여 줘요.
    const result = await login(email, password, rememberMe)
    if (result.ok && result.data !== null) {
      onLoggedIn(result.data, 'email')
      return
    }
    loginLock.current = false
    setSending(false)
    setError(result.message)
  }

// 여기부터는 화면 모양이에요. form의 onSubmit은 버튼을 클릭하거나 입력 중 Enter를 눌러 제출할 때 실행돼요.
// 중괄호는 JSX 안에서 실제 값을 꺼내는 표시예요. {sending ? '확인 중...' : '로그인'}은 조건에 따라 글자를 골라요.
  return (
    <main className="card">
      <h1>pentask</h1>
      {/* a는 주소를 여는 링크예요. 로그인 양식 밖에서 새 탭(_blank)으로 열어 입력 중인 내용을 그대로 둬요. */}
      <a
        className="java-practice-link"
        href="/java-practice.html"
        target="_blank"
        rel="noopener noreferrer"
        aria-labelledby="java-practice-title"
        aria-describedby="java-practice-hint"
      >
        <span className="material-symbols-outlined" aria-hidden="true">code</span>
        <strong id="java-practice-title">자바 체험 학습</strong>
        <span id="java-practice-hint">가입 없이<span className="sr-only"> 새 탭에서 열기</span></span>
        <span className="material-symbols-outlined" aria-hidden="true">open_in_new</span>
      </a>
      {notice !== '' && <p className="notice" role="status">{notice}</p>}

      <form onSubmit={submit} noValidate>
        {!confirming && <>
          <label>
            이메일
            <input
              type="email"
              autoFocus={focusEmail}
              value={email}
              onChange={(event) => setEmail(event.target.value)}
              autoComplete="username"
              disabled={busy}
            />
          </label>
          <label>
            비밀번호
            <input
              type="password"
              value={password}
              onChange={(event) => setPassword(event.target.value)}
              autoComplete="current-password"
              disabled={busy}
            />
          </label>
        </>}

        <div>
          <label className="remember-login">
            <input
              type="checkbox"
              checked={rememberMe}
              onChange={(event) => setRememberMe(event.target.checked)}
              disabled={busy && googleState !== 'confirm'}
              aria-describedby="remember-login-help"
            />
            이 기기에서 로그인 유지
          </label>
          <p id="remember-login-help" className="remember-login-help">
            개인 기기에서 체크하면 브라우저를 닫아도 로그인이 유지돼요.
            공용 PC에서는 체크를 해제하고, 사용 후 꼭 로그아웃하세요.
          </p>
        </div>

        {error !== '' && <p className="error" role="alert">{error}</p>}

        <button type="submit" disabled={busy} hidden={confirming}>
          {sending ? '확인 중...' : '로그인'}
        </button>
      </form>

      {sending ? <UnavailableGoogleLogin hint="이메일 로그인을 확인하고 있어요." /> : (
        <GoogleAuth purpose="login" rememberMe={rememberMe} onLoggedIn={user => onLoggedIn(user, 'google')} onLoginState={onLoginState} />
      )}

      {/* 로그인 답을 기다리는 동안에는 막는다. 늦게 온 로그인 성공이 가입 화면을 갑자기 없애지 않게 */}
      <button type="button" className="link" disabled={busy} hidden={confirming} onClick={onGoSignup}>
        처음이면 회원가입
      </button>
    </main>
  )
}

export default LoginForm
