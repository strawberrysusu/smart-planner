import { useEffect, useState } from 'react'
import { api, setSessionExpiredHandler, type User } from './api'
import CalendarPage from './CalendarPage'
import LoginForm from './LoginForm'
import MenuPage from './MenuPage'
import NotificationBell from './NotificationBell'
import SignupForm from './SignupForm'
import SurveyForm from './SurveyForm'
import TeamPage from './TeamPage'
import './App.css'

type Tab = 'calendar' | 'team' | 'menu'

function App() {
  // 로그인한 사람. undefined = 아직 확인 중, null = 로그인 안 함, 그 밖 = 로그인한 회원
  const [me, setMe] = useState<User | null | undefined>(undefined)
  // 로그인하지 않았을 때 보여 줄 화면
  const [screen, setScreen] = useState<'login' | 'signup'>('login')
  // 로그인 화면 위에 보여 줄 안내 문장
  const [notice, setNotice] = useState('')
  // 로그인한 뒤 보고 있는 메뉴
  const [tab, setTab] = useState<Tab>('calendar')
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

  // "로그아웃" 버튼 (메뉴 화면에 있다)
  async function logout() {
    const result = await api<null>('POST', '/api/auth/logout')
    // 서버에 닿지 못했으면 로그인이 그대로 남아 있으므로 화면도 그대로 둔다
    if (!result.ok && result.status !== 401) {
      window.alert(result.message)
      return
    }
    setMe(null)
    setScreen('login')
    setTab('calendar')
    setNotice('로그아웃했습니다.')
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
          setTab('calendar')
          setMe(user)
        }}
        onGoSignup={() => {
          setNotice('')
          setScreen('signup')
        }}
      />
    )
  }

  // 아직 설문을 하지 않았으면 설문부터
  if (me.situation === null || me.useType === null) {
    return (
      <SurveyForm
        onDone={(user) => {
          setMe(user)
          // 팀으로 쓰겠다고 했으면 팀 화면부터 보여 준다
          setTab(user.useType === 'TEAM' ? 'team' : 'calendar')
        }}
      />
    )
  }

  return (
    <div className="app">
      {/* 휴대폰에서는 아래 메뉴, PC에서는 왼쪽 메뉴 (모양은 App.css 가 정한다) */}
      <nav className="nav" aria-label="메뉴">
        <p className="nav-brand">스마트 플래너</p>
        <button type="button" aria-current={tab === 'calendar' ? 'page' : undefined} onClick={() => setTab('calendar')}>
          <svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
            <rect x="4" y="5" width="16" height="15" rx="2"></rect>
            <path d="M4 10h16M9 3v4M15 3v4"></path>
          </svg>
          내 캘린더
        </button>
        <button type="button" aria-current={tab === 'team' ? 'page' : undefined} onClick={() => setTab('team')}>
          <svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
            <circle cx="9" cy="9" r="3"></circle>
            <circle cx="17" cy="10" r="2.5"></circle>
            <path d="M3.5 19a5.5 5.5 0 0 1 11 0M14 19a4 4 0 0 1 7 0"></path>
          </svg>
          팀
        </button>
        <button type="button" aria-current={tab === 'menu' ? 'page' : undefined} onClick={() => setTab('menu')}>
          <svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
            <path d="M5 7h14M5 12h14M5 17h14"></path>
          </svg>
          메뉴
        </button>
      </nav>

      <main className="app-main">
        {/* 오른쪽 위의 종 버튼. 메뉴를 옮겨 다녀도 그대로 남아서 1분마다 알림을 확인한다 */}
        <NotificationBell />
        {tab === 'calendar' && <CalendarPage />}
        {tab === 'team' && <TeamPage />}
        {tab === 'menu' && <MenuPage me={me} onLogout={logout} onMeChange={setMe} />}
      </main>
    </div>
  )
}

export default App
