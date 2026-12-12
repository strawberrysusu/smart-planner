// 이 파일 한눈에 보기: SignupForm.tsx
//
// 가입할 때만 쓰는 화면이에요. LoginForm에서 가입 버튼을 누르면 App이 이 파일을 그려요.
// 화면에는 비밀번호 확인을 포함해 네 칸이 있지만 서버로 가는 값은 이메일·비밀번호·닉네임 세 개예요.
// 둘을 일부러 다르게 쓰고 제출해 보세요. 화면에서 막힌 경우 서버가 가입 요청을 받을 일도 없어요.
// 반대로 이미 가입한 이메일인지는 서버가 DB를 확인해야 알 수 있어요. auth/SignupValidator와 AuthController를 함께 읽어요.

import { useState } from 'react'
import { api, type User } from './api'
import { letterLimit } from './letters'

type Props = {
  onSignedUp: () => void // 가입에 성공하면 부른다
  onGoLogin: () => void // "로그인으로" 를 누르면 부른다
}

function SignupForm({ onSignedUp, onGoLogin }: Props) {
  // input에 적은 각 값을 따로 기억해요. 하나를 고쳐도 다른 칸이 그대로 남아 있어야 하니까요.
  // error가 비면 안내할 오류가 없는 상태예요. 조건이 맞을 때만 오류 문단을 그리는 부분도 아래에서 찾아봐요.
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
    // !==는 두 값이 다른지 봐요. 이 안의 return은 submit 전체를 여기서 끝내므로 아래 api를 실행하지 않아요.
    if (password !== passwordConfirm) {
      setError('비밀번호 확인이 일치하지 않습니다.')
      return
    }

    setSending(true)
    setError('')
    // api<User>에서 각괄호의 User는 성공하면 받을 자료의 모양이에요. { email, password, nickname }은
    // { email: email, password: password, nickname: nickname }의 축약이에요. 화면에서 받은 실제 값을 묶어서 보내요.
    const result = await api<User>('POST', '/api/auth/signup', { email, password, nickname })
    setSending(false)

    // 성공 번호만으로 믿지 않고, 서버가 만든 회원 정보까지 받았을 때만 가입된 것으로 본다
    if (result.ok && result.data !== null) {
// 가입이 끝나면 App이 로그인 화면을 열고 안내를 표시해요. 새로 만든 회원으로 로그인하는 절차는 따로 남아요.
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
