import { useState } from 'react'
import { api, type User } from './api'
import { letterLimit } from './letters'

type Props = {
  onSignedUp: () => void // 가입에 성공하면 부른다
  onGoLogin: () => void // "로그인으로" 를 누르면 부른다
}

function SignupForm({ onSignedUp, onGoLogin }: Props) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [passwordConfirm, setPasswordConfirm] = useState('')
  const [nickname, setNickname] = useState('')
  const [error, setError] = useState('')
  // 서버 답을 기다리는 동안 true. 버튼을 두 번 누르지 못하게 한다
  const [sending, setSending] = useState(false)

  async function submit(event: { preventDefault: () => void }) {
    // 폼의 기본 동작(페이지를 새로 여는 것)을 막는다
    event.preventDefault()

    // 두 번 적은 비밀번호가 같은지는 화면에서만 볼 수 있다. 나머지 규칙은 서버가 검사해서 알려 준다
    if (password !== passwordConfirm) {
      setError('비밀번호 확인이 일치하지 않습니다.')
      return
    }

    setSending(true)
    setError('')
    const result = await api<User>('POST', '/api/auth/signup', { email, password, nickname })
    setSending(false)

    // 성공 번호만으로 믿지 않고, 서버가 만든 회원 정보까지 받았을 때만 가입된 것으로 본다
    if (result.ok && result.data !== null) {
      onSignedUp()
    } else {
      setError(result.message)
    }
  }

  return (
    <main className="card">
      <h1>회원가입</h1>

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
          비밀번호 (8자 이상, 1234처럼 쉬운 것은 안 돼요)
          <input
            type="password"
            value={password}
            onChange={(event) => setPassword(event.target.value)}
            autoComplete="new-password"
          />
        </label>
        <label>
          비밀번호 확인
          <input
            type="password"
            value={passwordConfirm}
            onChange={(event) => setPasswordConfirm(event.target.value)}
            autoComplete="new-password"
          />
        </label>
        <label>
          닉네임 (20자 이하)
          {/* 서버(SignupValidator)와 같은 셈으로 20자까지 (이모지도 한 글자, letters.ts 의 letterLimit) */}
          <input type="text" value={nickname} autoComplete="nickname" {...letterLimit(nickname, 20, setNickname)} />
        </label>

        {error !== '' && <p className="error" role="alert">{error}</p>}

        <button type="submit" disabled={sending}>
          {sending ? '가입하는 중...' : '가입하기'}
        </button>
      </form>

      {/* 가입 답을 기다리는 동안에는 막는다 */}
      <button type="button" className="link" disabled={sending} onClick={onGoLogin}>
        이미 가입했으면 로그인
      </button>
    </main>
  )
}

export default SignupForm
