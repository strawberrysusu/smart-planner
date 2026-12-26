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
  type LogoutScope,
  type User,
} from './api'
import { ANSWER_DRAFT, clearAllDrafts, listDrafts, ORPHAN_DRAFT } from './drafts'
import { ErrorBoundary } from './ErrorBoundary'
import { NetworkBanner } from './NetworkBanner'
import { PwaUpdatePrompt } from './PwaUpdatePrompt'
import { queuePlannerAction } from './plannerLocation'
import { recoveryDeadline } from './recoveryDeadline'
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

type RecheckReason = 'conflict' | 'broadcast' | 'visible'

const ACCOUNT_CHANNEL = 'smart-planner-account'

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
  clearPlannerEntry(null)
}

function clearPlannerEntry(keepOwner: number | null) {
  const state = window.history.state
  if (!state?.planner || (keepOwner !== null && state.planner.owner === keepOwner)) return
  const next = { ...state }
  delete next.planner
  const url = new URL(window.location.href)
  url.searchParams.delete('search')
  window.history.replaceState(next, '', url.href)
}

// 로그인 화면에서도 언어를 바꿀 수 있어 안내문은 표시할 때 번역한다.
type LoginNotice = string | { deadline: string }

function Session() {
  const { language } = useSettingsPreferences().preferences
  useEffect(() => {
    document.documentElement.lang = language
    document.title = tr('pentask — 캘린더 & 할 일')
  }, [language])

  const [me, setMe] = useState<User | null | undefined>(undefined)
  const [screen, setScreen] = useState<'login' | 'signup'>('login')
  const [notice, setNotice] = useState<LoginNotice>('')
  const [startError, setStartError] = useState('')
  const [banner, setBanner] = useState('')
  const [showGoogleHelp, setShowGoogleHelp] = useState(false)

  const [attempt, setAttempt] = useState(0)

  const ready = useRef(false)
  const recheck = useRef({ running: false, again: false, reason: 'visible' as RecheckReason })
  const channel = useRef<BroadcastChannel | null>(null)

  useEffect(() => {
    let cancelled = false
    async function checkMe() {
      const result = await checkAccount('startup')
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        clearPlannerEntry(result.data.id)
        setCurrentUserId(result.data.id)
        setMe(result.data)
        setBanner(draftReminder(result.data.id))
      } else if (result.status === 401) {
        changeSession(null)
        setMe(null)
        if (result.code === SESSION_ENDED) {
          setNotice(result.serverText || result.message)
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

  const recheckAccount = useCallback(async (reason: RecheckReason) => {
    if (!ready.current) {
      return
    }
    const state = recheck.current
    if (state.running) {
      if (!state.again || reason === 'visible') state.reason = reason
      state.again = true
      return
    }
    state.reason = reason
    state.running = true
    do {
      state.again = false
      const why = state.reason
      const result = await checkAccount(why)
      if (result.ok && result.data !== null) {
        const user = result.data
        if (user.id !== getCurrentUserId()) {
          changeSession(user.id)
          setMe(user)
          setShowGoogleHelp(false)
          setNotice('')
          setBanner(tr('다른 탭에서 {0} 계정으로 로그인해서, 이 탭도 {1} 계정 화면으로 바꿨어요.', user.nickname, user.nickname))
        } else {
          setMe((prev) => (prev && prev.id === user.id && JSON.stringify(prev) !== JSON.stringify(user) ? user : prev))
        }
      } else if (result.status === 401 && getCurrentUserId() !== null) {
        changeSession(null)
        setMe(null)
        setScreen('login')
        setBanner('')
        if (result.code === SESSION_ENDED) {
          setNotice(result.serverText || result.message)
        } else {
          setNotice(
            why === 'broadcast' ? '다른 탭에서 로그아웃했습니다. 다시 로그인해 주세요.' : '로그인이 풀렸습니다. 다시 로그인해 주세요.',
          )
        }
      }
    } while (state.again)
    state.running = false
  }, [])

  useEffect(() => {
    setSessionExpiredHandler((result) => {
      changeSession(null)
      setMe(null)
      setScreen('login')
      setBanner('')
      setNotice(result.code === SESSION_ENDED ? result.message : '로그인이 만료되었습니다. 다시 로그인해 주세요.')
    })
    setAccountChangedHandler(() => {
      recheckAccount('conflict')
    })

    const accountChannel = typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel(ACCOUNT_CHANNEL)
    if (accountChannel !== null) {
      accountChannel.onmessage = () => {
        recheckAccount('broadcast')
      }
    }
    channel.current = accountChannel

    function onVisible() {
      if (document.visibilityState === 'visible') {
        recheckAccount('visible')
      }
    }
    document.addEventListener('visibilitychange', onVisible)

    // 달력이 뒤로 간 주소를 읽기 전에 이전 회원의 검색어를 비운다.
    function onHistoryChange() {
      if (ready.current) clearPlannerEntry(getCurrentUserId())
    }
    window.addEventListener('popstate', onHistoryChange, true)

    return () => {
      window.removeEventListener('popstate', onHistoryChange, true)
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

  const loggedIn = me !== null && me !== undefined
  useEffect(() => {
    if (!loggedIn) {
      return
    }
    return watchUserActivity(document, noteUserActivity)
  }, [loggedIn])

  function tellOtherTabs() {
    channel.current?.postMessage('changed')
  }

  function changeMe(user: User) {
    setMe((prev) => (prev && prev.id === user.id ? user : prev))
  }

  function patchMe(id: number, fields: Partial<Pick<User, 'nickname' | 'situation' | 'useType'>>) {
    setMe((prev) => (prev && prev.id === id ? { ...prev, ...fields } : prev))
  }

  function finishLogout(notice: LoginNotice, keepDrafts = false) {
    if (!keepDrafts) clearAllDrafts()
    changeSession(null)
    setMe(null)
    setScreen('login')
    setBanner('')
    setNotice(notice)
    tellOtherTabs()
  }

  async function logout(scope?: LogoutScope) {
    if (scope === 'password') {
      // 로그아웃을 고른 것이 아니므로 쓰던 면접 답은 다시 로그인한 뒤 이어 쓸 수 있게 둔다.
      finishLogout('비밀번호를 변경했습니다. 새 비밀번호로 로그인해 주세요.', true)
      return
    }
    if (scope === 'unlink-kakao' || scope === 'unlink-naver') {
      if (!me || getCurrentUserId() !== me.id) return
      const provider = scope === 'unlink-kakao' ? 'kakao' : 'naver'
      const result = await api<null>('DELETE', `/api/settings/social/${provider}`)
      if (getCurrentUserId() !== me.id || result.code === ACCOUNT_CHANGED || result.code === 'REAUTH_REQUIRED') return
      if (result.status !== 204) {
        void alertDialog(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
        return
      }
      finishLogout('간편 로그인 연결을 해제하고 모든 기기에서 로그아웃했어요.')
      return
    }
    if (scope === 'delete') {
      if (!me || getCurrentUserId() !== me.id) return
      const result = await api<{ status: string; scheduledFor: string }>('DELETE', '/api/account')
      if (getCurrentUserId() !== me.id || result.code === ACCOUNT_CHANGED || result.code === 'REAUTH_REQUIRED') return
      const deadline = recoveryDeadline(result.data?.scheduledFor)
      if (result.status !== 200 || result.data?.status !== 'PENDING_DELETION' || !deadline) {
        void alertDialog(result.status >= 400 && result.status < 500 && result.message
          ? result.message : tr('탈퇴 신청 결과를 확인할 수 없어요. 새로고침 후 로그인 상태를 확인해 주세요.'))
        return
      }
      finishLogout({ deadline })
      return
    }
    const all = scope === 'all'
    const result = await api<null>('POST', all ? '/api/settings/logout-all' : '/api/auth/logout')
    if (result.code === ACCOUNT_CHANGED) {
      return
    }
    if (all ? result.status !== 204 : !result.ok && result.status !== 401) {
      if (result.code !== 'REAUTH_REQUIRED' && getCurrentUserId() !== null) {
        void alertDialog(result.message || tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.'))
      }
      return
    }
    finishLogout(all ? '모든 기기에서 로그아웃했습니다.' : '로그아웃했습니다.')
  }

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
            setNotice('가입이 완료되었습니다. 로그인해 주세요.')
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
            notice={typeof notice === 'string' ? notice : tr('탈퇴를 신청했어요. {0} (한국 시간)까지 다시 로그인해 탈퇴를 취소할 수 있어요.', notice.deadline)}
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

  if (me.situation === null || me.useType === null) {
    return (
      <ErrorBoundary scope="survey" resetKey={me.id}>
        <SurveyForm
          key={me.id}
          email={me.email}
          googleLogin={showGoogleHelp}
          onDone={(user) => {
            if (user.useType === 'TEAM') queuePlannerAction('team')
            changeMe(user)
          }}
          onAlreadyDone={() => recheckAccount('visible')}
          onLogout={() => logout()}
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
          notificationSlot={(fallback, onUnread) => <NotificationBell fallback={fallback} onUnread={onUnread} />}
        />
      </div>
    </ErrorBoundary>
  )
}

function startErrorMessage(result: ApiResult<User>) {
  if (result.code === OFFLINE) return result.message
  const status = result.status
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
