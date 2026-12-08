import { useEffect, useState } from 'react'
import { api, setSessionExpiredHandler, type User } from './api'
import LoginForm from './LoginForm'
import SignupForm from './SignupForm'
import './App.css'

const FIRST_MESSAGE = '아직 서버에 물어보지 않았습니다.'

function App() {
  // 로그인한 사람. undefined = 아직 확인 중, null = 로그인 안 함, 그 밖 = 로그인한 회원
  const [me, setMe] = useState<User | null | undefined>(undefined)
  // 로그인하지 않았을 때 보여 줄 화면
  const [screen, setScreen] = useState<'login' | 'signup'>('login')
  // 로그인 화면 위에 보여 줄 안내 문장
  const [notice, setNotice] = useState('')
  // "서버에 인사하기" 버튼의 결과
  const [message, setMessage] = useState(FIRST_MESSAGE)
  // 처음 확인할 때 서버에 닿지 못했으면 true
  const [serverDown, setServerDown] = useState(false)

  // 화면이 처음 뜰 때 한 번 실행된다.
  // 개발할 때(npm run dev)는 React 가 일부러 두 번 실행한다. 그래서 cancelled 로 첫 번째 답을 버린다
  useEffect(() => {
    let cancelled = false

    // 서버에 "지금 로그인한 사람이 누구야?" 하고 물어본다.
    // 새로고침을 하면 화면이 기억하던 값은 사라지지만, 브라우저의 쿠키와 서버의 세션은 남아 있다
    async function checkMe() {
      const result = await api<User>('GET', '/api/auth/me')
      if (cancelled) {
        return
      }
      if (result.ok) {
        setMe(result.data)
      } else if (result.status === 401) {
        setMe(null)
      } else {
        setServerDown(true)
      }
    }
    checkMe()

    // 쓰는 도중에 로그인이 풀리면 로그인 화면으로 보낸다
    setSessionExpiredHandler(() => {
      setMe(null)
      setScreen('login')
      setNotice('로그인이 만료되었습니다. 다시 로그인해 주세요.')
    })

    return () => {
      cancelled = true
      setSessionExpiredHandler(null)
    }
  }, [])

  // "서버에 인사하기" 버튼
  async function askServer() {
    const result = await api<{ message: string }>('GET', '/api/hello')
    if (result.ok && result.data !== null) {
      setMessage(result.data.message)
    } else {
      setMessage(result.message)
    }
  }

  // "로그아웃" 버튼
  async function logout() {
    const result = await api<null>('POST', '/api/auth/logout')
    // 서버에 닿지 못했으면 로그인이 그대로 남아 있으므로 화면도 그대로 둔다
    if (!result.ok && result.status !== 401) {
      setMessage(result.message)
      return
    }
    setMe(null)
    setScreen('login')
    setNotice('로그아웃했습니다.')
    setMessage(FIRST_MESSAGE)
  }

  if (serverDown) {
    return (
      <main className="card">
        <h1>스마트 플래너</h1>
        <p className="error" role="alert">서버에 연결할 수 없습니다. 서버를 켠 뒤 새로고침해 주세요.</p>
      </main>
    )
  }

  // 확인이 끝나기 전에는 로그인 화면을 보여 주지 않는다. 로그인한 사람에게 로그인 폼이 잠깐 보이는 것을 막는다
  if (me === undefined) {
    return (
      <main className="card">
        <h1>스마트 플래너</h1>
        <p className="sub">확인 중...</p>
      </main>
    )
  }

  if (me === null && screen === 'signup') {
    return (
      <SignupForm
        onSignedUp={() => {
          setNotice('가입이 완료되었습니다. 로그인해 주세요.')
          setScreen('login')
        }}
        onGoLogin={() => {
          setNotice('')
          setScreen('login')
        }}
      />
    )
  }

  if (me === null) {
    return (
      <LoginForm
        notice={notice}
        onLoggedIn={(user) => {
          setNotice('')
          // 새로 로그인하면 인사 결과를 처음 문장으로 되돌린다
          setMessage(FIRST_MESSAGE)
          setMe(user)
        }}
        onGoSignup={() => {
          setNotice('')
          setScreen('signup')
        }}
      />
    )
  }

  return (
    <main className="card">
      <h1>스마트 플래너</h1>
      <p className="welcome">{me.nickname}님, 안녕하세요.</p>
      <button type="button" onClick={askServer}>
        서버에 인사하기
      </button>
      <p className="sub" role="status">{message}</p>
      <button type="button" className="link" onClick={logout}>
        로그아웃
      </button>
    </main>
  )
}

export default App
