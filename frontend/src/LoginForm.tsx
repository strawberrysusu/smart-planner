import { useState } from 'react'
import GoogleAuth from './GoogleAuth'
import { UnavailableGoogleLogin } from './GoogleLoginEntry'
import { login, type User } from './api'

type Props = {
  notice: string // 폼 위에 보여 줄 안내 문장 (없으면 빈 글자)
  onLoggedIn: (user: User) => void // 로그인에 성공하면 부른다
  onGoSignup: () => void // "회원가입" 을 누르면 부른다
}

function LoginForm({ notice, onLoggedIn, onGoSignup }: Props) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [rememberMe, setRememberMe] = useState(true)
  const [error, setError] = useState('')
  // 서버 답을 기다리는 동안 true. 버튼을 두 번 누르지 못하게 한다
  const [sending, setSending] = useState(false)

  const [googleSending, setGoogleSending] = useState(false)
  const busy = sending || googleSending

  async function submit(event: { preventDefault: () => void }) {
    // 폼의 기본 동작(페이지를 새로 여는 것)을 막는다
    event.preventDefault()
    if (busy) return

    setSending(true)
    setError('')
    const result = await login(email, password, rememberMe)
    setSending(false)

    if (result.ok && result.data !== null) {
      onLoggedIn(result.data)
    } else {
      setError(result.message)
    }
  }

  return (
    <main className="card">
      <h1>pentask</h1>
      {notice !== '' && <p className="notice" role="status">{notice}</p>}

      <form onSubmit={submit} noValidate>
        <label>
          이메일
          <input
            type="email"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            autoComplete="username"
          />
        </label>
        <label>
          비밀번호
          <input
            type="password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            autoComplete="current-password"
          />
        </label>

        <div>
          <label className="remember-login">
            <input
              type="checkbox"
              checked={rememberMe}
              onChange={(event) => setRememberMe(event.target.checked)}
              disabled={busy}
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

        <button type="submit" disabled={busy}>
          {sending ? '확인 중...' : '로그인'}
        </button>
      </form>

      {sending ? <UnavailableGoogleLogin hint="이메일 로그인을 확인하고 있어요." /> : <GoogleAuth purpose="login" rememberMe={rememberMe} onLoggedIn={onLoggedIn} onBusyChange={setGoogleSending} />}

      {/* 로그인 답을 기다리는 동안에는 막는다. 늦게 온 로그인 성공이 가입 화면을 갑자기 없애지 않게 */}
      <button type="button" className="link" disabled={busy} onClick={onGoSignup}>
        처음이면 회원가입
      </button>
    </main>
  )
}

export default LoginForm
