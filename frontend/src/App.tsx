import { useCallback, useEffect, useRef, useState } from 'react'
import {
  ACCOUNT_CHANGED,
  api,
  getCurrentUserId,
  noteTyping,
  SESSION_ENDED,
  setAccountChangedHandler,
  setCurrentUserId,
  setSessionExpiredHandler,
  type ApiResult,
  type User,
} from './api'
import CalendarPage from './CalendarPage'
import { ANSWER_DRAFT, clearAllDrafts, listDrafts, ORPHAN_DRAFT } from './drafts'
import { canLeavePage } from './leaveGuard'
import LoginForm from './LoginForm'
import MenuPage from './MenuPage'
import NotificationBell from './NotificationBell'
import RecommendPage from './RecommendPage'
import SignupForm from './SignupForm'
import SurveyForm from './SurveyForm'
import TeamPage from './TeamPage'
import './App.css'

// 아래(휴대폰)·왼쪽(PC) 메뉴의 칸. 4칸을 넘기지 않는다. 면접 연습, 목표, 설정 같은 것은 "메뉴" 화면 안에 넣는다
type Tab = 'calendar' | 'team' | 'recommend' | 'menu'

// 계정을 다시 확인하게 된 까닭. 안내 문장을 고를 때 쓴다
// conflict = 서버가 "다른 탭에서 계정이 바뀌었다"(409)고 알려 줌, broadcast = 다른 탭이 로그인·로그아웃을 알려 줌,
// visible = 다른 탭을 보다가 이 탭으로 돌아옴
type RecheckReason = 'conflict' | 'broadcast' | 'visible'

// 같은 브라우저의 탭끼리 "로그인했다 / 로그아웃했다"를 알리는 통로 이름
const ACCOUNT_CHANNEL = 'smart-planner-account'

// 이 계정이 저장하지 않고 둔 면접 답이 이 탭에 맡겨져 있으면 알려 줄 문장 (없으면 빈 글자).
// 쓰는 도중에 로그인이 풀려 다시 로그인한 사람이 어디서 이어 쓰면 되는지 알게 한다 (Codex 3차 1번)
function draftReminder(userId: number) {
  const count = listDrafts(ANSWER_DRAFT, userId).length + listDrafts(ORPHAN_DRAFT, userId).length
  return count > 0 ? '저장하지 않은 면접 답이 이 탭에 남아 있어요. 메뉴 > 면접 연습에서 이어서 쓸 수 있어요.' : ''
}

function App() {
  // 로그인한 사람. undefined = 아직 확인 중, null = 로그인 안 함, 그 밖 = 로그인한 회원
  const [me, setMe] = useState<User | null | undefined>(undefined)
  // 로그인하지 않았을 때 보여 줄 화면
  const [screen, setScreen] = useState<'login' | 'signup'>('login')
  // 로그인 화면 위에 보여 줄 안내 문장
  const [notice, setNotice] = useState('')
  // 로그인한 뒤 보고 있는 메뉴
  const [tab, setTab] = useState<Tab>('calendar')
  // 처음 확인이 실패했을 때 보여 줄 문장 (빈 글자 = 실패 아님)
  const [startError, setStartError] = useState('')
  // 다른 탭 때문에 계정이 바뀌었을 때 화면 위쪽에 보여 줄 안내
  const [banner, setBanner] = useState('')

  // 처음 확인을 몇 번째 하는지. "다시 시도"를 누르면 1 늘어나서 아래 확인이 다시 돈다
  const [attempt, setAttempt] = useState(0)

  // 처음 확인이 끝났는지. 끝나기 전에는 다시 확인하지 않는다
  const ready = useRef(false)
  // 다시 확인하는 중인지, 그사이 또 확인해 달라는 요청이 왔는지
  const recheck = useRef({ running: false, again: false, reason: 'visible' as RecheckReason })
  const channel = useRef<BroadcastChannel | null>(null)

  // 화면이 처음 뜰 때(그리고 "다시 시도"를 누를 때) 서버에 "지금 로그인한 사람이 누구야?" 하고 물어본다.
  // 새로고침을 하면 화면이 기억하던 값은 사라지지만, 브라우저의 쿠키와 서버의 세션은 남아 있다.
  // 개발할 때(npm run dev)는 React 가 일부러 두 번 실행한다. 그래서 cancelled 로 첫 번째 답을 버린다
  useEffect(() => {
    let cancelled = false
    async function checkMe() {
      const result = await api<User>('GET', '/api/auth/me')
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        setCurrentUserId(result.data.id)
        setMe(result.data)
        setBanner(draftReminder(result.data.id))
      } else if (result.status === 401) {
        setCurrentUserId(null)
        setMe(null)
        // 서버가 세션을 끝낸 까닭(30분 동안 쓰지 않음, 다른 곳에서 비밀번호가 바뀜)이 있으면 로그인 화면에 보여 준다
        if (result.code === SESSION_ENDED) {
          setNotice(result.message)
        }
      } else {
        setStartError(startErrorMessage(result))
        return
      }
      ready.current = true
    }
    checkMe()
    return () => {
      cancelled = true
    }
  }, [attempt])

  // 지금 누구인지 다시 물어서, 이 탭이 보여 주는 계정과 다르면 맞춘다.
  // 409 가 여러 번 겹쳐 와도 한 번씩 차례로 확인한다 (확인하는 동안 또 오면 끝난 뒤 한 번 더)
  const recheckAccount = useCallback(async (reason: RecheckReason) => {
    if (!ready.current) {
      return
    }
    const state = recheck.current
    state.reason = reason
    if (state.running) {
      state.again = true
      return
    }
    state.running = true
    do {
      state.again = false
      const why = state.reason
      // 다른 탭의 알림이나 서버의 409 때문에 묻는 것은 사람이 누른 요청이 아니므로 background 로 보낸다.
      // 이 탭으로 돌아와서(visible) 묻는 것은 사람이 한 일이다
      const result = await api<User>('GET', '/api/auth/me', undefined, { background: why !== 'visible' })
      if (result.ok && result.data !== null) {
        const user = result.data
        if (user.id !== getCurrentUserId()) {
          // 다른 계정이 로그인해 있다. 이 탭의 화면을 그 계정으로 새로 그린다 (예전 계정의 데이터는 모두 버린다)
          setCurrentUserId(user.id)
          setMe(user)
          setTab('calendar')
          setNotice('')
          setBanner(`다른 탭에서 ${user.nickname} 계정으로 로그인해서, 이 탭도 ${user.nickname} 계정 화면으로 바꿨어요.`)
        } else {
          // 같은 계정이어도 다른 탭에서 바뀐 것(설문을 마침, 닉네임)은 받아 둔다. 번호가 같아서 화면을 처음부터 다시 그리지는 않는다.
          // 그래서 다른 탭에서 설문을 마쳤으면 이 탭의 설문 화면이 닫힌다 (독립 리뷰 C5)
          setMe((prev) => (prev && prev.id === user.id && JSON.stringify(prev) !== JSON.stringify(user) ? user : prev))
        }
      } else if (result.status === 401 && getCurrentUserId() !== null) {
        // 아무도 로그인해 있지 않다 (다른 탭에서 로그아웃했거나 로그인이 풀림)
        setCurrentUserId(null)
        setMe(null)
        setScreen('login')
        setBanner('')
        if (result.code === SESSION_ENDED) {
          setNotice(result.message)
        } else {
          setNotice(
            why === 'broadcast' ? '다른 탭에서 로그아웃했습니다. 다시 로그인해 주세요.' : '로그인이 풀렸습니다. 다시 로그인해 주세요.',
          )
        }
      }
      // 서버에 닿지 못했으면 화면을 그대로 둔다. 다음 요청이나 다음 확인 때 다시 맞춘다
    } while (state.again)
    state.running = false
  }, [])

  // 화면이 처음 뜰 때 한 번: 로그인이 풀리거나 계정이 바뀐 것을 알아채는 장치들을 건다
  useEffect(() => {
    // 쓰는 도중에 로그인이 풀리면 로그인 화면으로 보낸다.
    // 서버가 끝낸 까닭(30분 동안 쓰지 않음, 다른 곳에서 비밀번호가 바뀜)을 보냈으면 그 문장을 보여 준다
    setSessionExpiredHandler((result) => {
      setCurrentUserId(null)
      setMe(null)
      setScreen('login')
      setBanner('')
      setNotice(result.code === SESSION_ENDED ? result.message : '로그인이 만료되었습니다. 다시 로그인해 주세요.')
    })
    // 서버가 "다른 탭에서 계정이 바뀌었다"고 알려 주면 지금 누구인지 다시 확인한다
    setAccountChangedHandler(() => {
      recheckAccount('conflict')
    })

    // 다른 탭에서 로그인·로그아웃하면 알려 준다 (이 기능이 없는 오래된 브라우저는 서버의 409 로 알아챈다)
    const accountChannel = typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel(ACCOUNT_CHANNEL)
    if (accountChannel !== null) {
      accountChannel.onmessage = () => {
        recheckAccount('broadcast')
      }
    }
    channel.current = accountChannel

    // 다른 탭을 보다가 이 탭으로 돌아오면 다시 확인한다
    function onVisible() {
      if (document.visibilityState === 'visible') {
        recheckAccount('visible')
      }
    }
    document.addEventListener('visibilitychange', onVisible)

    return () => {
      setSessionExpiredHandler(null)
      setAccountChangedHandler(null)
      accountChannel?.close()
      channel.current = null
      document.removeEventListener('visibilitychange', onVisible)
    }
  }, [recheckAccount])

  // 로그인한 동안: 입력 칸에 글자를 치는 것도 "쓰고 있다"로 서버에 알린다 (api.ts 의 noteTyping, 몇 분에 한 번만 보낸다).
  // 면접 답처럼 긴 글을 30분 넘게 쓰는 동안 로그아웃되지 않게 한다 (Codex 3차 1번)
  const loggedIn = me !== null && me !== undefined
  useEffect(() => {
    if (!loggedIn) {
      return
    }
    function onInput() {
      noteTyping()
    }
    document.addEventListener('input', onInput, true)
    return () => {
      document.removeEventListener('input', onInput, true)
    }
  }, [loggedIn])

  // 아래·왼쪽 메뉴로 다른 칸에 간다. 지금 화면에 저장하지 않은 글이 있으면(면접 연습의 답) 먼저 물어본다 (leaveGuard.ts)
  function goTo(next: Tab) {
    if (next !== tab && !canLeavePage()) {
      return
    }
    setTab(next)
  }

  // 다른 탭에 "이 브라우저의 로그인 상태가 바뀌었다"고 알린다
  function tellOtherTabs() {
    channel.current?.postMessage('changed')
  }

  // 설문을 마쳤을 때 (회원 정보 전체를 받는다).
  // 늦게 온 답이 다른 계정(또는 로그아웃한 뒤)의 것이면 반영하지 않는다
  function changeMe(user: User) {
    setMe((prev) => (prev && prev.id === user.id ? user : prev))
  }

  // 설정 화면에서 닉네임·상황·쓰는 방식 중 하나가 바뀌었을 때. 그 요청이 바꾼 칸만 넣는다.
  // 예전에는 답에 든 회원 정보 전체로 바꿔서, 늦게 온 닉네임 답이 그사이 바꾼 쓰는 방식(팀)을 예전 값(혼자)으로 되돌렸다 (Codex 3차 4번)
  function patchMe(id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) {
    setMe((prev) => (prev && prev.id === id ? { ...prev, ...fields } : prev))
  }

  // "로그아웃" 버튼 (메뉴 화면에 있다)
  async function logout() {
    const result = await api<null>('POST', '/api/auth/logout')
    // 다른 탭에서 이미 다른 계정으로 바뀌었다. 그 계정을 로그아웃시키지 않고, 화면만 그 계정으로 다시 맞춘다
    if (result.code === ACCOUNT_CHANGED) {
      return
    }
    // 서버에 닿지 못했으면 로그인이 그대로 남아 있으므로 화면도 그대로 둔다
    if (!result.ok && result.status !== 401) {
      window.alert(result.message)
      return
    }
    // 직접 로그아웃했으므로 이 탭에 맡겨 둔 저장하지 않은 글도 지운다 (같은 PC 를 다음에 쓰는 사람에게 남기지 않는다)
    clearAllDrafts()
    setCurrentUserId(null)
    setMe(null)
    setScreen('login')
    setTab('calendar')
    setBanner('')
    setNotice('로그아웃했습니다.')
    tellOtherTabs()
  }

  if (startError !== '') {
    return (
      <main className="card">
        <h1>스마트 플래너</h1>
        <p className="error" role="alert">
          {startError}
        </p>
        <button
          type="button"
          onClick={() => {
            setStartError('')
            setAttempt((n) => n + 1)
          }}
        >
          다시 시도
        </button>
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
          setCurrentUserId(user.id)
          setNotice('')
          setBanner(draftReminder(user.id))
          setTab('calendar')
          setMe(user)
          tellOtherTabs()
        }}
        onGoSignup={() => {
          setNotice('')
          setScreen('signup')
        }}
      />
    )
  }

  // 아직 설문을 하지 않았으면 설문부터.
  // key 에 회원 번호를 주면, 계정이 바뀔 때 화면을 처음부터 새로 그린다 (예전 계정의 값이 남지 않는다)
  if (me.situation === null || me.useType === null) {
    return (
      <SurveyForm
        key={me.id}
        onDone={(user) => {
          changeMe(user)
          // 팀으로 쓰겠다고 했으면 팀 화면부터 보여 준다
          setTab(user.useType === 'TEAM' ? 'team' : 'calendar')
        }}
        onAlreadyDone={() => recheckAccount('visible')}
        onLogout={logout}
      />
    )
  }

  return (
    // key 가 회원 번호라서, 다른 탭 때문에 계정이 바뀌면 아래 화면(달력, 팀, 메뉴, 종)을 모두 새로 만든다.
    // 예전 계정의 달력·팀 데이터가 새 계정 화면에 남지 않는다
    <div className="app" key={me.id}>
      {/* 휴대폰에서는 아래 메뉴, PC에서는 왼쪽 메뉴 (모양은 App.css 가 정한다) */}
      <nav className="nav" aria-label="메뉴">
        <p className="nav-brand">스마트 플래너</p>
        <button type="button" aria-current={tab === 'calendar' ? 'page' : undefined} onClick={() => goTo('calendar')}>
          <svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
            <rect x="4" y="5" width="16" height="15" rx="2"></rect>
            <path d="M4 10h16M9 3v4M15 3v4"></path>
          </svg>
          내 캘린더
        </button>
        <button type="button" aria-current={tab === 'team' ? 'page' : undefined} onClick={() => goTo('team')}>
          <svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
            <circle cx="9" cy="9" r="3"></circle>
            <circle cx="17" cy="10" r="2.5"></circle>
            <path d="M3.5 19a5.5 5.5 0 0 1 11 0M14 19a4 4 0 0 1 7 0"></path>
          </svg>
          팀
        </button>
        <button type="button" aria-current={tab === 'recommend' ? 'page' : undefined} onClick={() => goTo('recommend')}>
          <svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
            <rect x="4" y="4" width="16" height="16" rx="3"></rect>
            <circle cx="9" cy="9" r="1.2" fill="currentColor"></circle>
            <circle cx="15" cy="9" r="1.2" fill="currentColor"></circle>
            <circle cx="9" cy="15" r="1.2" fill="currentColor"></circle>
            <circle cx="15" cy="15" r="1.2" fill="currentColor"></circle>
          </svg>
          추천
        </button>
        <button type="button" aria-current={tab === 'menu' ? 'page' : undefined} onClick={() => goTo('menu')}>
          <svg aria-hidden="true" width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
            <path d="M5 7h14M5 12h14M5 17h14"></path>
          </svg>
          메뉴
        </button>
      </nav>

      <main className="app-main">
        {/* 오른쪽 위의 종 버튼. 메뉴를 옮겨 다녀도 그대로 남아서 1분마다 알림을 확인한다 */}
        <NotificationBell />
        {banner !== '' && (
          <div className="account-banner" role="status">
            <p>{banner}</p>
            <button type="button" className="text-button" onClick={() => setBanner('')}>
              닫기
            </button>
          </div>
        )}
        {tab === 'calendar' && <CalendarPage />}
        {tab === 'team' && <TeamPage meId={me.id} />}
        {tab === 'recommend' && <RecommendPage />}
        {tab === 'menu' && <MenuPage me={me} onLogout={logout} onMeChange={patchMe} />}
      </main>
    </div>
  )
}

// 처음 확인이 실패했을 때의 안내. 서버에 닿지 못한 것인지, 서버가 오류를 낸 것인지, 그 밖인지 나눠서 알려 준다
function startErrorMessage(result: ApiResult<User>) {
  const status = result.status
  // 0 = 요청이 닿지 못함, 502·503·504 = 중간(화면 서버나 nginx)이 스프링 서버에 닿지 못함
  if (status === 0 || status === 502 || status === 503 || status === 504) {
    return '서버에 연결할 수 없습니다. 서버가 켜져 있는지 확인한 뒤 다시 시도해 주세요.'
  }
  if (status >= 500) {
    return `서버 안에서 오류가 났습니다. (상태 코드 ${status}) 잠시 뒤 다시 시도해 주세요.`
  }
  if (status >= 200 && status < 300) {
    return '서버 응답을 이해하지 못했습니다. 화면 서버의 /api 연결 설정을 확인해 주세요.'
  }
  return `로그인 상태를 확인하지 못했습니다. (상태 코드 ${status}) 주소가 맞는지 확인한 뒤 다시 시도해 주세요.`
}

export default App
