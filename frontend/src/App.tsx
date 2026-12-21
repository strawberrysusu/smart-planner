// 이 파일 한눈에 보기: App.tsx
//
// 로그인 전에 무엇을 보여 줄지, 로그인한 사람에게는 어느 화면을 열지 정해요.
// main.tsx가 <App />을 그리면 React가 App 함수를 실행해요. 함수가 돌려주는 태그 묶음(JSX)이 화면에 보여요.
// 문서 맨 위부터 모든 함수를 한 번에 실행하는 방식과 달라요. 버튼에 연결한 함수는 그 버튼을 눌러야 실행돼요.
//
// 처음에는 아래에서 'if (me === undefined)'를 찾고 다음 네 장면을 순서대로 읽어 보세요.
// ① 확인 중(undefined) → ② 로그인하지 않음(null, LoginForm 또는 SignupForm)
// ③ 로그인했지만 설문 항목이 비어 있음(SurveyForm) → ④ 준비 끝(PlannerApp).
// 예를 들어 첫 가입에 성공한 시점은 여전히 ②예요. 로그인 후 서버에서 받은 회원 정보가 있어야 ③으로 가요.
// 관련 서버 파일은 auth/AuthController.java와 survey/SurveyController.java예요.

import { lazy, Suspense, useCallback, useEffect, useRef, useState } from 'react'
import {
  ACCOUNT_CHANGED,
  api,
  getCurrentUserId,
  checkAccount,
  noteUserActivity,
  OFFLINE,
  SESSION_ENDED,
  setAccountChangedHandler,
  setCurrentUserId,
  setSessionExpiredHandler,
  type ApiResult,
  type User,
} from './api'
import { ANSWER_DRAFT, clearAllDrafts, listDrafts, ORPHAN_DRAFT } from './drafts'
import { ErrorBoundary } from './ErrorBoundary'
import { NetworkBanner } from './NetworkBanner'
import { PwaUpdatePrompt } from './PwaUpdatePrompt'
import { watchUserActivity, whenFirstVisible } from './sessionActivity'
import { alertDialog } from './ui/confirmDialog'
import './ui/confirmDialog.css'
import './App.css'
import './LoginLayout.css'
import { tr } from './i18n'
import { useSettingsPreferences } from './settingsPreferences'

const ScheduleAccountHelp = lazy(() => import('./ui/components/ScheduleAccountHelp').then(m => ({ default: m.ScheduleAccountHelp })))
const PlannerApp = lazy(() => import('./PlannerApp'))
const SignupForm = lazy(() => import('./SignupForm'))
const SurveyForm = lazy(() => import('./SurveyForm'))
const LoginForm = lazy(() => import('./LoginForm'))
const LoginPreview = lazy(() => import('./LoginPreview'))
const NotificationBell = lazy(() => import('./NotificationBell'))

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
  return count > 0 ? tr('저장하지 않은 면접 답이 이 탭에 남아 있어요. 설정 > 면접 연습에서 이어서 쓸 수 있어요.') : ''
}

function App() {
  return (
    <>
      <NetworkBanner />
      <PwaUpdatePrompt />
      <Suspense fallback={<main className="card" role="status">{tr('확인 중...')}</main>}>
        <Session />
      </Suspense>
    </>
  )
}

function changeSession(id: number | null) {
  setCurrentUserId(id)
  const state = window.history.state
  if (!state?.planner) return
  const next = { ...state }
  delete next.planner
  window.history.replaceState(next, '')
}

function Session() {
  // 설정에서 언어를 바꾸면 여기부터 다시 그려서 모든 화면의 글자가 함께 바뀌어요.
  const { language } = useSettingsPreferences().preferences
  // lang은 브라우저가 글꼴·줄바꿈·화면 읽기 목소리를 고를 때 써요.
  useEffect(() => {
    document.documentElement.lang = language
    document.title = tr('pentask — 캘린더 & 할 일')
  }, [language])

  // 로그인한 사람. undefined = 아직 확인 중, null = 로그인 안 함, 그 밖 = 로그인한 회원
  // useState는 이 화면이 다음에 다시 그려질 때까지 값을 기억하게 해요. [현재 값, 바꿔 달라고 요청하는 함수]를 받아요.
  // User | null | undefined에서 |는 '이 셋 중 하나'예요. setMe(회원 정보)를 부르면 새 값으로 App이 다시 실행돼요.
  const [me, setMe] = useState<User | null | undefined>(undefined)
  // 로그인하지 않았을 때 보여 줄 화면
  const [screen, setScreen] = useState<'login' | 'signup'>('login')
  // 로그인 화면 위에 보여 줄 안내 문장
  const [notice, setNotice] = useState('')
  // 처음 확인이 실패했을 때 보여 줄 문장 (빈 글자 = 실패 아님)
  const [startError, setStartError] = useState('')
  // 다른 탭 때문에 계정이 바뀌었을 때 화면 위쪽에 보여 줄 안내
  const [banner, setBanner] = useState('')
  const [showGoogleHelp, setShowGoogleHelp] = useState(false)

  // 처음 확인을 몇 번째 하는지. "다시 시도"를 누르면 1 늘어나서 아래 확인이 다시 돈다
  const [attempt, setAttempt] = useState(0)

  // 처음 확인이 끝났는지. 끝나기 전에는 다시 확인하지 않는다
  // useRef는 다음 번에도 읽을 수 있는 보관함이에요. .current를 바꾸는 것만으로는 화면을 다시 그리지 않아요.
  // 예를 들어 재확인이 이미 실행 중인지는 내부에서만 알면 돼요. 화면에 보여 줄 안내문은 위의 useState로 관리해요.
  const ready = useRef(false)
  // 다시 확인하는 중인지, 그사이 또 확인해 달라는 요청이 왔는지
  const recheck = useRef({ running: false, again: false, reason: 'visible' as RecheckReason })
  const channel = useRef<BroadcastChannel | null>(null)

  // 화면이 처음 뜰 때(그리고 "다시 시도"를 누를 때) 서버에 "지금 로그인한 사람이 누구야?" 하고 물어본다.
  // 새로고침을 하면 화면이 기억하던 값은 사라지지만, 브라우저의 쿠키와 서버의 세션은 남아 있다.
  // 개발할 때(npm run dev)는 React 가 일부러 두 번 실행한다. 그래서 cancelled 로 첫 번째 답을 버린다
  useEffect(() => {
    let cancelled = false
    // useEffect 안의 코드는 React가 화면을 반영한 뒤 실행해요. 맨 아래 [attempt]는 다시 실행할 조건이에요.
    // await 뒤 결과를 기다리는 사이 이 화면이 닫힐 수 있어요. 닫힌 뒤 도착한 답은 cancelled 검사로 버려요.
    // 401이면 로그인 창을 열 수 있지만 서버에 아예 닿지 못했으면 로그인 여부를 모르므로 '다시 시도'를 보여 줘요.
    async function checkMe() {
      const result = await checkAccount('startup')
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        setCurrentUserId(result.data.id)
        setMe(result.data)
        setBanner(draftReminder(result.data.id))
      } else if (result.status === 401) {
        changeSession(null)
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
    const stopWaiting = whenFirstVisible(document, checkMe)
    return () => {
      stopWaiting()
      cancelled = true
    }
  }, [attempt])

  // 지금 누구인지 다시 물어서, 이 탭이 보여 주는 계정과 다르면 맞춘다.
  // 409 가 여러 번 겹쳐 와도 한 번씩 차례로 확인한다 (확인하는 동안 또 오면 끝난 뒤 한 번 더)
  // 예를 들어 A 탭이 7번 회원을 보여 주는데 B 탭에서 9번으로 로그인하면 브라우저 쿠키는 이미 바뀌었어요.
  // 이 함수는 /me에서 지금 회원을 다시 읽어요. useCallback은 같은 함수를 다른 코드에 계속 넘길 수 있게 기억해요.
  // do 블록을 한 번 실행한 뒤, 기다리는 사이 요청이 더 들어왔다면 while 조건 때문에 다시 한 번 확인해요.
  const recheckAccount = useCallback(async (reason: RecheckReason) => {
    if (!ready.current) {
      return
    }
    const state = recheck.current
    if (state.running) {
      // 기다리는 복귀 확인을 뒤늦은 자동 알림으로 덮어쓰지 않는다.
      if (!state.again || reason === 'visible') state.reason = reason
      state.again = true
      return
    }
    state.reason = reason
    state.running = true
    do {
      state.again = false
      const why = state.reason
      // 다른 탭의 알림이나 서버의 409 때문에 묻는 것은 사람이 누른 요청이 아니므로 background 로 보낸다.
      // 이 탭으로 돌아와서(visible) 묻는 것은 사람이 한 일이다
      const result = await checkAccount(why)
      if (result.ok && result.data !== null) {
        const user = result.data
        if (user.id !== getCurrentUserId()) {
          // 다른 계정이 로그인해 있다. 이 탭의 화면을 그 계정으로 새로 그린다 (예전 계정의 데이터는 모두 버린다)
          changeSession(user.id)
          setMe(user)
          setShowGoogleHelp(false)
          setNotice('')
          setBanner(tr('다른 탭에서 {0} 계정으로 로그인해서, 이 탭도 {1} 계정 화면으로 바꿨어요.', user.nickname, user.nickname))
        } else {
          // 같은 계정이어도 다른 탭에서 바뀐 것(설문을 마침, 닉네임)은 받아 둔다. 번호가 같아서 화면을 처음부터 다시 그리지는 않는다.
          // 그래서 다른 탭에서 설문을 마쳤으면 이 탭의 설문 화면이 닫힌다 (독립 리뷰 C5)
          setMe((prev) => (prev && prev.id === user.id && JSON.stringify(prev) !== JSON.stringify(user) ? user : prev))
        }
      } else if (result.status === 401 && getCurrentUserId() !== null) {
        // 아무도 로그인해 있지 않다 (다른 탭에서 로그아웃했거나 로그인이 풀림)
        changeSession(null)
        setMe(null)
        setScreen('login')
        setBanner('')
        if (result.code === SESSION_ENDED) {
          setNotice(result.message)
        } else {
          setNotice(
            why === 'broadcast' ? tr('다른 탭에서 로그아웃했습니다. 다시 로그인해 주세요.') : tr('로그인이 풀렸습니다. 다시 로그인해 주세요.'),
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
      changeSession(null)
      setMe(null)
      setScreen('login')
      setBanner('')
      setNotice(result.code === SESSION_ENDED ? result.message : tr('로그인이 만료되었습니다. 다시 로그인해 주세요.'))
    })
    // 서버가 "다른 탭에서 계정이 바뀌었다"고 알려 주면 지금 누구인지 다시 확인한다
    setAccountChangedHandler(() => {
      recheckAccount('conflict')
    })

    // 다른 탭에서 로그인·로그아웃하면 알려 준다 (이 기능이 없는 오래된 브라우저는 서버의 409 로 알아챈다)
    // BroadcastChannel은 같은 사이트의 탭끼리 신호를 주고받는 브라우저 기능이에요.
    // 회원의 개인 정보를 서로 전달할 필요 없이 '바뀌었음'만 알리고 각 탭이 직접 서버에 확인해요.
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

  useEffect(() => {
    function onOnline() {
      if (startError !== '') {
        setStartError('')
        setAttempt(n => n + 1)
      } else {
        void recheckAccount('visible')
      }
    }
    window.addEventListener('online', onOnline)
    return () => window.removeEventListener('online', onOnline)
  }, [startError, recheckAccount])

  // 보이는 탭의 실제 조작만 알린다. 탭 복귀는 위의 /me 확인 자체가 활동이므로 /alive 를 중복 호출하지 않는다.
  const loggedIn = me !== null && me !== undefined
  useEffect(() => {
    if (!loggedIn) {
      return
    }
    return watchUserActivity(document, noteUserActivity)
  }, [loggedIn])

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
  // Partial은 일부 칸만 있어도 된다는 뜻이고 Pick은 User에서 고쳐도 되는 칸 이름을 고르는 타입이에요.
  // 예를 들어 { nickname: '새 이름' }을 보내면 ...prev로 원래 값을 먼저 복사하고 ...fields로 닉네임만 덮어요.
  function patchMe(id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) {
    setMe((prev) => (prev && prev.id === id ? { ...prev, ...fields } : prev))
  }

  // 설문 화면과 달력의 메뉴에서 누르는 "로그아웃" 버튼이 이 함수를 함께 써요.
  // 로그아웃 요청을 서버가 처리해야 기기에 남아 있던 로그인 정보도 정리돼요. 실패했을 때 탭을 닫는 것만으로
  // 로그아웃됐다고 볼 수 없어요. 성공했을 때만 다른 탭에 알려 주는 흐름도 함께 찾아보세요.
  async function logout() {
    const result = await api<null>('POST', '/api/auth/logout')
    // 다른 탭에서 이미 다른 계정으로 바뀌었다. 그 계정을 로그아웃시키지 않고, 화면만 그 계정으로 다시 맞춘다
    if (result.code === ACCOUNT_CHANGED) {
      return
    }
    // 서버에 닿지 못했으면 로그인이 그대로 남아 있으므로 화면도 그대로 둔다
    if (!result.ok && result.status !== 401) {
      void alertDialog(result.message)
      return
    }
    // 직접 로그아웃했으므로 이 탭에 맡겨 둔 저장하지 않은 글도 지운다 (같은 PC 를 다음에 쓰는 사람에게 남기지 않는다)
    clearAllDrafts()
    changeSession(null)
    setMe(null)
    setScreen('login')
    setBanner('')
    setNotice(tr('로그아웃했습니다.'))
    tellOtherTabs()
  }

  // 아래쪽은 위에서부터 처음으로 만족한 조건의 return에서 끝나요. LoginForm에 건네는 onLoggedIn 같은 함수는
  // 자식이 일을 마쳤을 때 여기로 소식을 돌려주는 콜백이에요. 마지막 PlannerApp에는 알림 버튼 자체도 전달해요.
  if (startError !== '') {
    return (
      <main className="card">
        <h1>pentask</h1>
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
          {tr('다시 시도')}
        </button>
      </main>
    )
  }

  // 확인이 끝나기 전에는 로그인 화면을 보여 주지 않는다. 로그인한 사람에게 로그인 폼이 잠깐 보이는 것을 막는다
  if (me === undefined) {
    return (
      <main className="card">
        <h1>pentask</h1>
        <p className="sub">{tr('확인 중...')}</p>
      </main>
    )
  }

  if (me === null && screen === 'signup') {
    return (
      <ErrorBoundary scope="signup" resetKey="signup">
        <SignupForm
          onSignedUp={() => {
            setNotice(tr('가입이 완료되었습니다. 로그인해 주세요.'))
            setScreen('login')
          }}
          onGoLogin={() => {
            setNotice('')
            setScreen('login')
          }}
        />
      </ErrorBoundary>
    )
  }

  if (me === null) {
    return (
      <ErrorBoundary scope="login" resetKey="login">
        <div className="login-layout">
          <LoginForm
            notice={notice}
            onLoggedIn={(user, method) => {
              setShowGoogleHelp(method === 'google')
              changeSession(user.id)
              setNotice('')
              setBanner(draftReminder(user.id))
              setMe(user)
              tellOtherTabs()
            }}
            onGoSignup={() => {
              setNotice('')
              setScreen('signup')
            }}
          />
          <LoginPreview />
        </div>
      </ErrorBoundary>
    )
  }

  // 아직 설문을 하지 않았으면 설문부터.
  // key 에 회원 번호를 주면, 계정이 바뀔 때 화면을 처음부터 새로 그린다 (예전 계정의 값이 남지 않는다)
  if (me.situation === null || me.useType === null) {
    return (
      <ErrorBoundary scope="survey" resetKey={me.id}>
        <SurveyForm
          key={me.id}
          email={me.email}
          googleLogin={showGoogleHelp}
          onDone={(user) => {
            changeMe(user)
          }}
          onAlreadyDone={() => recheckAccount('visible')}
          onLogout={logout}
        />
      </ErrorBoundary>
    )
  }

  return (
    <ErrorBoundary scope="planner" resetKey={me.id}>
      <div className="planner-root" key={me.id}>
        {banner !== '' && (
          <div className="planner-banner" role="status">
            <p>{banner}</p>
            <button type="button" className="text-button" onClick={() => setBanner('')}>
              {tr('닫기')}
            </button>
          </div>
        )}
        {showGoogleHelp && (
          <div className="flex shrink-0 items-center justify-center gap-2 bg-light-primary-soft dark:bg-dark-primary-soft text-light-on-primary-soft dark:text-dark-on-primary-soft">
            <ScheduleAccountHelp email={me.email} onLogout={logout} />
            <button type="button" aria-label={tr('일정 도움말 닫기')} onClick={() => setShowGoogleHelp(false)}
              className="grid size-10 shrink-0 place-items-center rounded-full hover:bg-black/5 dark:hover:bg-white/10">
              <span className="material-symbols-outlined text-[18px]" aria-hidden="true">close</span>
            </button>
          </div>
        )}
        <PlannerApp
          me={me}
          onLogout={logout}
          onMeChange={patchMe}
          notificationSlot={fallback => <NotificationBell fallback={fallback} />}
        />
      </div>
    </ErrorBoundary>
  )
}

// 처음 확인이 실패했을 때의 안내. 서버에 닿지 못한 것인지, 서버가 오류를 낸 것인지, 그 밖인지 나눠서 알려 준다
function startErrorMessage(result: ApiResult<User>) {
  if (result.code === OFFLINE) return result.message
  const status = result.status
  // 0 = 요청이 닿지 못함, 502·503·504 = 중간(화면 서버나 nginx)이 스프링 서버에 닿지 못함
  if (status === 0 || status === 502 || status === 503 || status === 504) {
    return tr('서버에 연결할 수 없습니다. 서버가 켜져 있는지 확인한 뒤 다시 시도해 주세요.')
  }
  if (status >= 500) {
    return tr('서버 안에서 오류가 났습니다. (상태 코드 {0}) 잠시 뒤 다시 시도해 주세요.', status)
  }
  if (status >= 200 && status < 300) {
    return tr('서버 응답을 이해하지 못했습니다. 화면 서버의 /api 연결 설정을 확인해 주세요.')
  }
  return tr('로그인 상태를 확인하지 못했습니다. (상태 코드 {0}) 주소가 맞는지 확인한 뒤 다시 시도해 주세요.', status)
}

export default App
