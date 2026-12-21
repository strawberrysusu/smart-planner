// 이 파일 한눈에 보기: TeamPage.tsx
// [어느 화면인가요]
// 현재 PlannerApp 에서 팀 기능 창을 열면 보이는 화면이에요. 팀을 만들고 코드로 가입하거나,
// 가입한 팀의 달력·팀원·초대 코드를 확인하고 팀에서 나갈 수 있어요.
// 일정 한 건에 참석할 사람을 초대하는 기능은 "일정 도구 → 팀 약속·부재중"의 TeamToolsPanel.tsx 에 있어요.
// 팀에 들어가는 초대 코드와 개별 일정의 초대를 구분해요.
//
// [처음 읽을 순서]
// ① TeamPage 가 GET /api/teams/me 로 지금 들어간 팀을 물어봐요.
// ② 팀이 없으면 NoTeam 을 보여 줘요. 예를 들어 "스터디"라고 적고 만들면 create 가 팀 이름을 보내요.
// ③ 답이 오면 applyTeam 이 현재 팀을 바꿔요. InviteCode 에서 코드를 복사해 다른 회원에게 알려 줄 수 있어요.
// ④ TeamCalendar 가 월별 일정을 받고 MonthView 가 달력 칸을 그려요. 이 팀 달력은 조회용이에요.
// ⑤ 팀에서 나갈 때는 leave 가 화면에서 본 팀 번호를 함께 보내요. 중간에 소속이 바뀌었다면 다시 확인해요.
//
// [문법을 먼저 읽어 봐요]
// - React 의 컴포넌트는 입력을 받아 화면을 그리는 함수예요. 이 파일에는 여러 화면 조각이 함께 들어 있어요.
// - useState 는 현재 값과 바꿀 함수를 주고 useRef 는 화면을 다시 그리지 않고도 읽고 바꿀 보관 칸을 줘요.
// - useEffect 는 화면이 나타나거나 정해 둔 값이 바뀌면 실행할 일을 등록해요. 끝에서 정리할 함수를 돌려줄 수도 있어요.
// - api 는 서버에 부탁하는 공통 도구예요. await 는 답을 기다렸다가 같은 함수의 다음 줄로 넘어가요.

// import 는 같은 프로젝트의 화면과 계산 도구를 이 파일에서 쓰기 위한 준비예요.
// ScheduleDetails 는 일정 상세, MonthView 는 월 달력이라 개인과 팀에서 같은 모양을 쓸 수 있어요.
import { ScheduleDetails } from './ui/components/InspectorDrawer'
import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { ACCOUNT_CHANGED, api, type ApiResult } from './api'
import { monthKey, todayKey } from './dates'
import { letterLimit } from './letters'
import type { Member, MemberMonth, Team, TeamMonth } from './types'
import { MonthView } from './ui/components/MonthView'
import { memberFromUser, noLabelCategory } from './ui/data/calendarConfig'
import { labelOn, teamCategories, teamCategoryId, teamEvents } from './ui/data/serverEvents'
import { slicesForDay } from './ui/utils/eventDay'
import type { CalendarCategoryConfig, CalendarEvent, MemberConfig } from './ui/types/calendar'
import BackLink from './ui/components/BackLink'
import { confirmDialog } from './ui/confirmDialog'
import {
  calculateDaySpoons,
  formatSliceTime,
  formatEventSchedule,
  formatMonthDay,
  formatSignedSpoons,
  formatSpoonCount,
  getCalendarLabel,
  getEventColorClasses,
  getSpoonMeterTone,
  setCalendarConfig,
} from './ui/utils/calendarUtils'
import { tr } from './i18n'

// 안내 문구 자체예요. 작은따옴표로 감싼 두 문장을 + 로 붙여 하나로 만들어요. 실제 공개 범위는 서버가 결정해요.
// 팀에 들어가기 전에, 그리고 팀 화면에서 보여 주는 공유 안내
const SHARING_NOTICE =
  '팀에 들어가면 팀원이 내 라벨과 일정(제목·시간)을 볼 수 있어요. 팀에 들어가기 전에 넣은 일정도 보여요. ' +
  '보여 주고 싶지 않은 일정은 내 캘린더에서 "나만 보기"를 고르면, 팀원에게는 "비공개 일정"과 시간만 보여요.'

// 이 탭으로 돌아올 때 visibilitychange 와 focus 가 거의 같이 오는 경우가 많다. 이 시간 안에 온 두 번째 신호는 건너뛴다
const BACK_AGAIN_MS = 2000

// type 은 값의 종류와 모양을 정해요. | 로 나열한 세 가지 중 하나만 이유로 전달할 수 있어요.
// 내 팀을 받아 오는 까닭. first = 처음 열 때, changed = 다른 화면에서 팀이 바뀐 것을 알았을 때,
// focus = 팀이 없는 화면을 보다가 이 탭으로 돌아왔을 때 (그사이 다른 탭이나 휴대폰에서 팀에 들어갔을 수 있다)
type LoadWhy = 'first' | 'changed' | 'focus'

// 내 팀을 받아 오지 못했을 때: 보여 줄 까닭(message)과 "다시 시도"가 다시 할 일(why, reason)
type LoadFailure = { message: string; why: LoadWhy; reason: string }

// useWhenBack 처럼 use 로 시작하는 React 도구 묶음을 사용자 정의 훅이라고 해요.
// 팀이 없을 때와 있을 때 다시 읽을 대상은 다르지만, 탭으로 돌아왔는지 감지하는 방법은 같아서 함께 써요.
// 이 탭으로 돌아오면(다른 탭을 보다 돌아옴 = visibilitychange, 다른 창을 쓰다 이 창을 누름 = focus) onBack 을 부른다.
// enabled 가 false 인 동안에는 듣지 않는다. onBack 은 그릴 때마다 새로 만들어져도 되도록 가장 최근 것을 ref 에 담아 둔다
function useWhenBack(onBack: () => void, enabled: boolean) {
  // 최신 동작을 latest.current 에 넣어 둬요. 현재 화면을 다시 그려도 매번 브라우저에 새로 등록할 필요가 없어요.
  const latest = useRef(onBack)
  useEffect(() => {
    latest.current = onBack
  })
  useEffect(() => {
    // 꺼 두면 바로 끝내요. 켜졌을 때만 아래의 두 신호를 들어요.
    if (!enabled) {
      return
    }
    let last = 0
    // handle 은 탭이 숨겨져 있으면 실행하지 않아요. Date.now() 는 현재 시점을 밀리초 단위 숫자로 줘요.
    function handle() {
      if (document.visibilityState !== 'visible') {
        return
      }
      const now = Date.now()
      // 두 신호 사이가 2,000밀리초보다 짧으면 같은 복귀로 봐요. 통과하면 최신 onBack 을 불러요.
      if (now - last < BACK_AGAIN_MS) {
        return
      }
      last = now
      latest.current()
    }
    // addEventListener 는 브라우저에 사건이 일어나면 함수를 부르라고 등록해요.
    // 돌아온 정리 함수에서 같은 이름으로 등록을 풀어 한 번 돌아왔는데 여러 번 실행되는 일을 막아요.
    document.addEventListener('visibilitychange', handle)
    window.addEventListener('focus', handle)
    return () => {
      document.removeEventListener('visibilitychange', handle)
      window.removeEventListener('focus', handle)
    }
  }, [enabled])
}

// 팀 화면. 팀이 없으면 만들기·들어가기, 있으면 초대 코드와 팀 캘린더.
// meId = 로그인한 회원 번호 (팀 캘린더에서 내 일정을 알아보려고 쓴다)
// meId 는 지금 접속한 내 번호예요. showHolidays? 는 생략할 수 있고 생략하면 공휴일을 보여 줘요.
function TeamPage({
  meId,
  showHolidays = true,
  dailyCapacity = 10,
  onAddEvent,
  onBack,
}: {
  meId: number
  showHolidays?: boolean
  dailyCapacity?: number
  onAddEvent: (date: string) => void
  /** 기능 창을 닫는 동작이에요. 넘기면 팀 제목 위에 뒤로 가기 버튼을 그려요. */
  onBack?: () => void
}) {
  // 내 팀. undefined = 확인 중이거나 확인하지 못함, null = 팀 없음
  // 서버 확인 전부터 가입 양식을 띄우지 않으려면 "아직 모름"과 "정말 팀 없음"을 구분해야 해요.
  const [team, setTeam] = useState<Team | null | undefined>(undefined)
  // 내 팀을 받아 오지 못했을 때의 까닭 (null = 실패 아님). 이때는 "다시 시도" 버튼을 같이 보여 준다 (독립 리뷰 C9)
  const [failure, setFailure] = useState<LoadFailure | null>(null)
  // 다른 화면에서 팀이 바뀐 것을 알았을 때의 안내. "닫기"를 누르거나, 팀을 만들거나 들어가거나 나가면 지운다 (독립 리뷰 C6)
  const [notice, setNotice] = useState('')
  // 나가기가 실패했을 때의 안내 (팀 칸 안에 보인다)
  // error 는 나가기 실패, busy 는 처리 중이라 잠시 누르지 못하는 상태예요. 첫 조회 실패와 별개로 다뤄요.
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  // 팀 정보 카드를 펼쳤는지. 처음엔 접어 두어 "팀에서 나가기"를 실수로 누르지 않게 해요.
  const [infoOpen, setInfoOpen] = useState(false)
  const [membersRevision, setMembersRevision] = useState(0)
  // 팀을 바꾸는 일(받아 오기, 만들기, 들어가기, 나가기)을 할 때마다 1 늘리는 번호.
  // 받아 오기의 답이 늦게 와도, 그사이 일어난 나가기·들어가기의 결과를 예전 답으로 덮지 않는다 (독립 리뷰 C6)
  // 예를 들어 조회 1번 뒤 가입 2번이 먼저 완료되면, 늦게 도착한 1번의 "팀 없음"은 버려야 해요.
  const teamSeq = useRef(0)

  // 내 팀을 서버에서 받아 와서 보여 준다. why = 받는 까닭 (위의 LoadWhy), reason = changed 일 때 안내 앞에 붙일 까닭.
  // 받는 동안의 화면은 부르는 쪽이 정한다 (다시 받을 때는 아래 reloadTeam 이 "불러오는 중..."으로 바꾼 뒤 부른다,
  // 팀이 없는 화면에서 탭으로 돌아왔을 때는 보던 화면을 그대로 둔 채 부른다)
  // useCallback 은 조건이 그대로일 때 같은 함수를 다시 꺼내 쓸 수 있게 해요.
  const fetchTeam = useCallback(async (why: LoadWhy, reason: string) => {

    // + 로 먼저 번호를 하나 올리고 mine 에 이번 번호를 적어 둬요. api 뒤의 <...> 는 성공 응답의 모양이에요.
    const mine = ++teamSeq.current
    const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
    if (mine !== teamSeq.current) {
      // 그사이 다른 일이 팀을 바꿨거나 화면이 사라졌다. 이 답은 낡았으므로 쓰지 않는다
      return
    }
    // team 이 null 이어도 "가입한 팀이 없다"는 정상 응답이에요. 성공했다면 직전 조회 오류도 지워요.
    if (result.ok && result.data !== null) {
      const next = result.data.team
      setTeam(next)
      setFailure(null)
      if (why === 'changed') {
        // 안내는 다시 받아 온 결과를 보고 만든다 (받기 전에 "다시 불러왔어요"라고 미리 말하지 않는다)
        setNotice(`${reason} ${next === null ? tr('지금은 들어가 있는 팀이 없어요.') : tr('지금 들어가 있는 팀({0})을 다시 불러왔어요.', next.name)}`)
      } else if (why === 'focus' && next !== null) {
        setNotice(tr('다른 화면에서 팀에 들어가 있어서 그 팀({0})을 불러왔어요.', next.name))
      }
    // 사용자가 직접 시도한 일이라면 실패 이유와 재시도에 필요한 정보를 함께 보관해요.
    } else if (why !== 'focus') {
      setFailure({ message: result.message, why, reason })
    }
    // focus 때 받지 못했으면 보던 화면(팀 없음)을 그대로 둔다. 다음에 돌아올 때 다시 묻는다
  }, [])

  // 낡은 팀 화면을 내리고 "불러오는 중..."을 보여 준 뒤 다시 받아 온다 (다른 화면에서 팀이 바뀜, "다시 시도").
  // 예전에는 다시 받기가 실패하면 낡은 팀 이름 아래에 "불러오는 중..."과 "다시 불러왔어요"가 함께 남았다 (독립 리뷰 C6)
  // 다시 받기 전에 화면을 초기화해요. 아래 void 는 비동기 함수의 결과를 이 자리에서 기다리지 않는다는 뜻이에요.
  const reloadTeam = useCallback(
    (why: LoadWhy, reason: string) => {
      setTeam(undefined)
      setFailure(null)
      setNotice('')
      setError('')
      void fetchTeam(why, reason)
    },
    [fetchTeam],
  )

  // teamChanged 는 팀이 바뀐 신호를 한곳에 모아요. 404는 찾지 못함, 409는 현재 상태와 맞지 않는 경우예요.
  // 다른 화면에서 팀이 바뀐 것을 알았을 때 (팀 캘린더가 다른 팀의 달력이나 404 를 받음, 나가기·만들기·들어가기가 409): 다시 받아 온다
  const teamChanged = useCallback(
    (reason: string) => {
      reloadTeam('changed', reason)
    },
    [reloadTeam],
  )

  // 만들기·들어가기·나가기가 성공했을 때: 서버가 돌려준 팀(나가기면 null)을 그대로 보여 주고 예전 안내는 지운다.
  // 그 전에 보낸 받아 오기의 답이 늦게 와도 이 결과를 덮지 못하게 번호를 올린다
  // 서버가 새 팀을 알려 줬다면 다시 묻지 않고 바로 적용해요. 나가기에 성공하면 null 로 바꿔 가입 양식으로 돌아가요.
  const applyTeam = useCallback((next: Team | null) => {
    teamSeq.current += 1
    setTeam(next)
    setFailure(null)
    setNotice('')
    setError('')
  }, [])

  // 처음 열 때 내 팀을 받아 온다 (fetchTeam 의 first 와 같은 일). 화면이 사라지면 번호를 올려서 늦게 온 답을 버린다
  // 맨 끝 [] 는 이 화면이 처음 붙을 때 일을 시작하라는 뜻이에요. 정리할 때는 요청 순번을 올려 무효로 만들어요.
  useEffect(() => {
    const seq = teamSeq
    const mine = ++seq.current
    // load 는 첫 팀 정보를 읽어요. 정상 응답이면 team 을 넣고, 실패했다면 다시 시도할 수 있게 why 를 first 로 기억해요.
    async function load() {
      const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
      if (mine !== seq.current) {
        return
      }
      if (result.ok && result.data !== null) {
        setTeam(result.data.team)
      } else {
        setFailure({ message: result.message, why: 'first', reason: '' })
      }
    }
    load()
    return () => {
      seq.current += 1
    }
  }, [])

  // 팀이 없는 화면이나 불러오기에 실패한 화면을 보다가 이 탭으로 돌아오면 내 팀을 다시 물어본다.
  // 그사이 다른 탭이나 휴대폰에서 팀에 들어갔거나, 끊겼던 연결이 돌아왔을 수 있다 (독립 리뷰 C8·C9).
  // 팀이 있을 때는 팀 캘린더가 돌아올 때마다 달력을 다시 받아 오고, 그 답으로 팀이 바뀐 것도 알아챈다
  // 복귀 시 이전에 실패했던 동작을 다시 하거나 팀 없음 상태만 조용히 확인해요. 팀이 있으면 아래 달력에서 갱신해요.
  useWhenBack(() => {
    if (failure !== null) {
      reloadTeam(failure.why, failure.reason)
    } else if (team === null) {
      void fetchTeam('focus', '')
    }
  }, team === null || failure !== null)

  // 팀 캘린더가 받아 온 팀원 목록으로 내 팀의 팀원 목록을 바꾼다.
  // useCallback 으로 감싸서 TeamPage 를 다시 그려도 같은 함수가 넘어가게 한다 (그래야 팀 캘린더가 쓸데없이 다시 받아 오지 않는다)
  const updateMembers = useCallback((members: Member[]) => {
    // prev 는 가장 최근 팀 정보예요. ...prev 로 이름과 초대 코드 같은 값을 보존한 채 members 만 바꿔요.
    setTeam((prev) => (prev ? { ...prev, members } : prev))
  }, [])

  async function toggleInfo() {
    setInfoOpen(!infoOpen)
    setError('')
    if (infoOpen) {
      return
    }
    const mine = teamSeq.current
    const result = await api<{ team: Team | null }>('GET', '/api/teams/me')
    if (mine !== teamSeq.current || !result.ok || result.data === null) {
      return
    }
    const next = result.data.team
    if (next === null || next.id !== team?.id) {
      teamChanged(tr('팀 정보가 바뀌었어요.'))
      return
    }
    if (next.members.map((m) => m.id).join() !== team.members.map((m) => m.id).join()) {
      setMembersRevision((n) => n + 1)
    }
    setTeam(next)
  }

  async function manage(path: string, body: { teamId: number; userId?: number }, message: string, confirmLabel: string) {
    const confirmed = await confirmDialog({ message, confirmLabel, cancelLabel: tr('취소'), danger: true })
    if (!confirmed) {
      return
    }
    setBusy(true)
    setError('')
    const result = await api<{ team: Team | null }>('POST', path, body)
    setBusy(false)
    if (result.ok && result.data !== null) {
      applyTeam(result.data.team)
      if (body.userId !== undefined) {
        setMembersRevision((n) => n + 1)
      }
    } else if (result.status === 409 && result.code !== ACCOUNT_CHANGED) {
      teamChanged(tr('팀 정보가 바뀌었어요.'))
    } else {
      setError(result.message)
    }
  }

  async function leave(teamId: number) {
    const confirmed = await confirmDialog({
      message: tr('팀에서 나갈까요? 마지막 한 명이 나가면 팀이 없어져요.'),
      confirmLabel: tr('팀에서 나가기'),
      cancelLabel: tr('취소'),
      danger: true,
    })
    if (!confirmed) {
      return
    }
    setBusy(true)
    setError('')
    // 지금 화면이 보여 주는 팀의 번호를 같이 보낸다. 서버는 지금 내 팀과 다르면 아무것도 하지 않고 409 로 답한다
    const result = await api<null>('POST', '/api/teams/leave', { teamId })
    setBusy(false)
    // 성공하면 소속을 비워요. 계정이 바뀐 오류와 같은 계정의 팀만 바뀐 오류를 구분해 팀만 바뀌었을 때 다시 읽어요.
    if (result.ok) {
      applyTeam(null)
    } else if (result.status === 409 && result.code !== ACCOUNT_CHANGED) {
      // 다른 화면에서 이미 팀을 나갔거나 다른 팀에 들어갔다
      teamChanged(tr('팀 정보가 바뀌었어요.'))
    } else {
      setError(result.message)
    }
  }

  // JSX 는 HTML 처럼 화면을 적는 문법이에요. 아래 조건 ? A : B 는 조건에 맞으면 A, 아니면 B 를 그려요.
  // notice 가 빈 글자일 때 null 이라서 안내 자리를 비워요. "닫기"를 누르면 그 값이 다시 비어요.
  // 다른 화면에서 팀이 바뀌었을 때의 안내 띠 (모양은 App 의 계정 안내 띠 .account-banner 를 같이 쓴다)
  const noticeBox =
    notice === '' ? null : (
      <div className="account-banner" role="status">
        <p>{notice}</p>
        <button type="button" className="text-button" onClick={() => setNotice('')}>
          {tr('닫기')}
        </button>
      </div>
    )

  // 화면 갈림길 1. 가입 여부를 아직 모를 때예요. 요청 중이거나 실패 안내와 재시도 버튼이 필요한 상태예요.
  if (team === undefined) {
    // 받아 오는 중이거나 받지 못했다. 받지 못했으면 까닭과 "다시 시도"를 보여 준다 (예전에는 오류 한 줄만 남고 누를 것이 없었다)
    return (
      <>
        <div className="page-head">
          <div className="page-head-stack">
            {onBack && <BackLink onClick={onBack} label={tr('돌아가기')} />}
            <h1>{tr('팀')}</h1>
          </div>
        </div>
        {failure === null ? (
          <p className="sub">{tr('불러오는 중...')}</p>
        ) : (
          <div className="account-banner">
            <p className="error" role="alert">
              {failure.why === 'changed' ? tr('팀 정보를 다시 받아 오지 못했어요. {0}', failure.message) : failure.message}
            </p>
            <button type="button" className="text-button" onClick={() => reloadTeam(failure.why, failure.reason)}>
              {tr('다시 시도')}
            </button>
          </div>
        )}
      </>
    )
  }

  // 화면 갈림길 2. 가입한 팀이 없다고 확인된 경우예요. NoTeam 에 가입 성공과 변경 감지 시 할 일을 넘겨요.
  if (team === null) {
    return (
      <>
        {noticeBox}
        <NoTeam onJoined={applyTeam} onTeamChanged={teamChanged} onBack={onBack} />
      </>
    )
  }

  // 서버도 팀원 목록의 첫 번째 사람을 방장으로 본다
  const ownerId = team.members[0]?.id
  const isOwner = ownerId === meId

  // 화면 갈림길 3. 팀이 있을 때예요. 팀 이름과 초대 코드, 나가기 버튼, 팀원 목록을 teamInfo 에 먼저 담아 둬요.
  // members.map 은 각 팀원에 대해 한 번씩 실행돼요. 회원 번호를 key 로 써서 이름이 같아도 구분해요.
  // 팀 정보(초대 코드·팀원·나가기)는 달력 오른쪽 패널 아래에 붙인다 (좁은 화면에서는 달력 아래)
  // 처음엔 팀 이름 줄만 보이고, 오른쪽 ▼ 를 눌러야 안내·초대 코드·팀원·나가기 버튼이 펼쳐져요.
  // 나가기 버튼은 펼친 칸의 맨 아래에 두어 손이 잘 가지 않게 해요.
  const teamInfo = (
      <section className="panel team-info" aria-labelledby="team-info-title">
        <button
          type="button"
          className="w-full flex items-center justify-between gap-3 text-left bg-transparent border-0 p-0 cursor-pointer text-light-on-surface dark:text-dark-on-surface"
          aria-expanded={infoOpen}
          data-team-info-toggle
          onClick={() => { void toggleInfo() }}
        >
          <h2 id="team-info-title" className="font-headline text-headline-md m-0">
            {team.name}
          </h2>
          <span className="inline-flex items-center gap-1 shrink-0 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            {infoOpen ? tr('접기##팀 설정') : tr('팀 설정')}
            <span
              className={`material-symbols-outlined text-[22px] transition-transform ${infoOpen ? 'rotate-180' : ''}`}
              aria-hidden="true"
            >
              expand_more
            </span>
          </span>
        </button>
        {infoOpen && (
        <div className="team-info-body flex flex-col gap-3 w-full">
        <p className="sub small">
          {tr('팀원은 내 라벨과 일정(제목·시간)을 볼 수 있어요. 숨기고 싶은 일정은 내 캘린더에서 "나만 보기"로 바꿔 주세요.')}
        </p>
        <p className="sub small">
          {tr('할 일은 내 계정에만 저장되어 팀원과 공유되지 않아요. 함께 보려면 일정으로 추가해 주세요.')}
        </p>
        <InviteCode key={team.inviteCode} code={team.inviteCode} />
        {isOwner && (
          <button
            type="button"
            className="btn-secondary self-start"
            disabled={busy}
            onClick={() => {
              void manage(
                '/api/teams/invite-code',
                { teamId: team.id },
                tr('초대 코드를 새로 만들까요? 지금 코드로는 더 들어올 수 없어요.'),
                tr('새 코드 만들기'),
              )
            }}
          >
            {tr('새 코드 만들기')}
          </button>
        )}
        <h3 className="font-title text-title-sm">{tr('팀원 {0}명', team.members.length)}</h3>
        <ul className="flex flex-wrap gap-1.5 m-0 p-0 list-none">
          {team.members.map((member) => (
            <li
              key={member.id}
              className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-light-surface-container dark:bg-dark-surface-container font-body text-body-sm text-light-on-surface dark:text-dark-on-surface"
            >
              <span className="inline-flex items-center justify-center w-5 h-5 rounded-full bg-light-primary-soft dark:bg-dark-primary-soft text-light-primary dark:text-dark-primary font-label text-[0.625rem]">
                {member.nickname.slice(0, 1)}
              </span>
              {member.nickname}
              {member.id === ownerId && <span className="sub small">{tr('방장')}</span>}
              {isOwner && member.id !== meId && (
                <button
                  type="button"
                  className="text-button"
                  aria-label={tr('{0} 내보내기', member.nickname)}
                  disabled={busy}
                  onClick={() => {
                    void manage(
                      '/api/teams/members/remove',
                      { teamId: team.id, userId: member.id },
                      tr('{0}님을 팀에서 내보낼까요? 다시 못 들어오게 하려면 초대 코드도 새로 만들어 주세요.', member.nickname),
                      tr('내보내기'),
                    )
                  }}
                >
                  {tr('내보내기')}
                </button>
              )}
            </li>
          ))}
        </ul>
        <div className="pt-2 border-t border-light-outline-variant dark:border-dark-outline-variant">
          <button
            type="button"
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full border border-light-error/40 text-light-error dark:text-dark-error font-label text-label-sm hover:bg-light-error-container dark:hover:bg-dark-error-container transition-colors disabled:opacity-60"
            disabled={busy}
            onClick={() => { void leave(team.id) }}
          >
            <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
              logout
            </span>
            {tr('팀에서 나가기')}
          </button>
        </div>
        </div>
        )}
        {error !== '' && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
      </section>
  )

  // TeamCalendar 에 infoSlot 으로 위에서 만든 팀 정보를 넣어요. key 가 바뀌면 이전 달력의 선택과 내용도 초기화돼요.
  return (
    <>
      {noticeBox}
      {/* 팀이 있을 때도 제목 위쪽 같은 자리에서 뒤로 갈 수 있게 해요. */}
      <div className="page-head">
        <div className="page-head-stack">
          {onBack && <BackLink onClick={onBack} label={tr('돌아가기')} />}
          <h1>{tr('팀')}</h1>
        </div>
      </div>
      {/* key: 다른 팀이 되면 팀 캘린더를 새로 만든다 (예전 팀의 달력이 새 팀 이름 아래에 남지 않게) */}
      <TeamCalendar
        key={team.id}
        team={team}
        membersRevision={membersRevision}
        meId={meId}
        showHolidays={showHolidays}
        dailyCapacity={dailyCapacity}
        onMembers={updateMembers}
        onTeamChanged={teamChanged}
        infoSlot={teamInfo}
        onAddEvent={onAddEvent}
      />
    </>
  )
}

// NoTeamProps 는 팀이 없는 화면이 바깥에 결과를 알리는 두 방법이에요. () => void 는 실행하고 값을 돌려받지 않는 함수예요.
// 팀이 없을 때: 팀 만들기와 초대 코드로 들어가기
type NoTeamProps = {
  onJoined: (team: Team) => void
  onTeamChanged: (reason: string) => void // 다른 화면에서 이미 팀에 들어간 것을 알았을 때
  /** 팀 화면을 닫는 동작이에요. 넘기면 제목 위에 뒤로 가기 버튼을 그려요. */
  onBack?: () => void
}

// 팀 이름과 초대 코드는 서로 다른 입력이에요. 처리 중 표시와 실패 설명은 함께 써요.
function NoTeam({ onJoined, onTeamChanged, onBack }: NoTeamProps) {
  const [name, setName] = useState('')
  const [code, setCode] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  // 만들기·들어가기의 답을 처리한다. 409(이미 팀에 있음)는 다른 화면에서 팀에 들어간 경우라 내 팀을 다시 받아 온다
  // ApiResult<{ team: Team }> 은 요청이 성공하면 team 칸이 든 응답을 기대한다는 말이에요.
  function handle(result: ApiResult<{ team: Team }>) {
    if (result.ok && result.data !== null) {
      onJoined(result.data.team)
    } else if (result.status === 409 && result.code !== ACCOUNT_CHANGED) {
      onTeamChanged(result.message)
    } else {
      setError(result.message)
    }
  }

  // create 는 "새 팀 만들기"의 제출 동작이에요. preventDefault 로 브라우저의 페이지 이동을 막고 팀 이름만 보내요.
  async function create(event: { preventDefault: () => void }) {
    event.preventDefault()
    setBusy(true)
    setError('')
    const result = await api<{ team: Team }>('POST', '/api/teams', { name })
    setBusy(false)
    handle(result)
  }

  // join 은 "초대 코드로 들어가기"에서 불려요. 주소가 /join 이고 보낼 칸 이름은 서버가 받는 inviteCode 예요.
  async function join(event: { preventDefault: () => void }) {
    event.preventDefault()
    setBusy(true)
    setError('')
    const result = await api<{ team: Team }>('POST', '/api/teams/join', { inviteCode: code })
    setBusy(false)
    handle(result)
  }

  // 아래 form 두 개에는 각자의 onSubmit 이 있어요. 만들기 버튼과 들어가기 버튼을 눌렀을 때 부르는 함수가 달라요.
  // 서버를 기다리는 동안 둘 다 disabled 로 잠가 다른 요청을 또 보내지 않게 해요.
  return (
    <>
      <div className="page-head">
        <div className="page-head-stack">
          {onBack && <BackLink onClick={onBack} label={tr('돌아가기')} />}
          <h1>{tr('팀')}</h1>
        </div>
      </div>
      <p className="sub">{tr('팀을 만들면 초대 코드가 생겨요. 코드를 받은 친구가 들어오면 서로의 달력을 같이 볼 수 있어요.')}</p>
      {/* 들어가기 전에 무엇이 보이는지 분명히 알려 준다 (지난 일정도 보인다) */}
      <p className="notice-box on-page">{tr(SHARING_NOTICE)}</p>

      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      <div className="team-forms">
        <form className="panel" onSubmit={create} noValidate>
          <h2>{tr('새 팀 만들기')}</h2>
          <label>
            {tr('팀 이름 (20자 이하)')}
            <input type="text" value={name} {...letterLimit(name, 20, setName)} />
          </label>
          <button type="submit" className="btn-primary" disabled={busy}>
            {tr('만들기')}
          </button>
        </form>

        <form className="panel" onSubmit={join} noValidate>
          <h2>{tr('초대 코드로 들어가기')}</h2>
          <label>
            {tr('초대 코드 (6자리)')}
            <input
              type="text"
              value={code}
              maxLength={10}
              autoCapitalize="characters"
              autoComplete="off"
              onChange={(event) => setCode(event.target.value)}
            />
          </label>
          <button type="submit" className="btn-primary" disabled={busy}>
            {tr('들어가기')}
          </button>
        </form>
      </div>
    </>
  )
}

// InviteCode 는 받은 코드를 보여 주고 복사를 시도해요. code: string 은 글자를 받아야 한다는 뜻이에요.
// 초대 코드와 복사 버튼.
// TeamPage 가 key 로 초대 코드를 주므로, 코드가 바뀌면(다른 팀) 이 칸이 새로 만들어져서 "복사했어요"가 남지 않는다
function InviteCode({ code }: { code: string }) {
  // 복사 결과. idle = 아직 안 누름, copied = 복사함, failed = 브라우저가 복사를 막음
  const [copy, setCopy] = useState<'idle' | 'copied' | 'failed'>('idle')

  // copyCode 는 클립보드에 쓰는 작업이 끝나야 copied 로 바꿔요. try 도중 실패하면 catch 에서 failed 로 바꿔요.
  async function copyCode() {
    try {
      await navigator.clipboard.writeText(code)
      setCopy('copied')
    } catch {
      // 브라우저가 클립보드를 막았거나(권한), https 가 아닌 주소라 복사 기능이 없을 때. 예전에는 아무 말도 없었다 (독립 리뷰 C7)
      setCopy('failed')
    }
  }

  // 복사 결과에 따라 단추 문구와 직접 복사 안내를 바꿔요. 사용자가 실제로 복사할 코드 자체도 계속 보여 줘요.
  return (
    <>
      <div className="flex items-center gap-2 flex-wrap">
        <span className="sub small">{tr('초대 코드')}</span>
        <span className="font-mono text-title-lg tracking-[0.18em] text-light-on-surface dark:text-dark-on-surface">
          {code}
        </span>
        <button type="button" className="btn-secondary" onClick={copyCode}>
          {copy === 'copied' ? tr('복사했어요') : tr('복사')}
        </button>
      </div>
      {copy === 'failed' && (
        <p className="error small" role="alert">
          {tr('복사하지 못했어요. 코드를 직접 적어 주세요.')}
        </p>
      )}
    </>
  )
}

// 팀 화면에서도 내가 설정한 하루 기준량을 써요. 부모 화면에서 로그인한 사람의 값을 넘겨줘요.
// TeamCalendarProps 는 현재 팀 정보와 날짜 표시 설정, 변경을 알릴 함수, 팀 정보 화면을 받는 모양이에요.
// 팀 캘린더: 날짜 칸마다 팀원들의 라벨, 고른 날짜의 팀원별 라벨과 일정
type TeamCalendarProps = {
  team: Team
  membersRevision: number
  showHolidays: boolean
  dailyCapacity: number
  meId: number // 로그인한 회원 번호
  onMembers: (members: Member[]) => void // 받아 온 팀원 목록을 알려 준다
  onTeamChanged: (reason: string) => void // 서버가 다른 팀의 달력이나 404 를 줬을 때 (다른 화면에서 팀이 바뀜)
  infoSlot: ReactNode // 오른쪽 패널 아래에 붙일 팀 정보 카드
  onAddEvent: (date: string) => void // 내 달력에 일정을 추가한다 (팀원에게 함께 보인다)
}

function TeamCalendar({
  team,
  membersRevision,
  meId,
  showHolidays,
  dailyCapacity,
  onMembers,
  onTeamChanged,
  infoSlot,
  onAddEvent,
}: TeamCalendarProps) {
  const [selected, setSelected] = useState(() => todayKey())
  const year = Number(selected.slice(0, 4))
  const month = Number(selected.slice(5, 7)) - 1
  const [data, setData] = useState<{ calendar: TeamMonth; revision: number } | null>(null)
  const [loadError, setLoadError] = useState('')
  // 같은 달을 다시 받아 오고 싶을 때 1 늘린다 ("다시 시도", 이 탭으로 돌아옴, 보고 있는 달에서 "오늘")
  const [reloadKey, setReloadKey] = useState(0)
  // 오른쪽 패널에 펼쳐 볼 일정 (팀 달력은 읽기만 하므로 상세만 보여 준다)
  const [selectedEventId, setSelectedEventId] = useState<string | null>(null)
  // 지금 보고 있는 달 ("2026-12")
  const viewMonth = selected.slice(0, 7)

  // 보고 있는 달이 바뀌거나 다시 받아 오기를 부탁받으면 팀 캘린더를 받아 온다.
  // 같은 달을 다시 받는 동안에는 보던 달력을 그대로 두고(깜빡이지 않게), 답이 오면 바꾼다
  useEffect(() => {
    let cancelled = false
    // load 는 보고 있는 달을 주소에 넣어 서버에 요청해요. 예를 들어 /api/teams/calendar?month=2026-12 예요.
    async function load() {
      setLoadError('')
      const result = await api<TeamMonth>('GET', `/api/teams/calendar?month=${viewMonth}`)
      // 응답을 기다리다가 다른 달이나 다른 팀으로 넘어갔으면 이 응답은 버려요.
      if (cancelled) {
        return
      }
      if (result.ok && result.data !== null) {
        // 서버는 지금 내 팀의 달력을 준다. 그 팀이 이 화면이 보여 주던 팀과 다르면 (다른 화면에서 팀을 바꿈)
        // 다른 팀의 달력을 이 팀 이름 아래에 그리지 않고, 내 팀을 다시 받아 온다
        if (result.data.teamId !== team.id) {
          onTeamChanged(tr('팀 정보가 바뀌었어요.'))
          return
        }
        if (result.data.month !== viewMonth) {
          setLoadError(tr('서버 응답을 이해하지 못했습니다. 잠시 뒤 다시 시도해 주세요.'))
          return
        }
        setData({ calendar: result.data, revision: membersRevision })
        onMembers(result.data.members.map((m) => ({ id: m.userId, nickname: m.nickname })))
      } else if (result.status === 404) {
        // 404 = 지금은 팀이 없다 (다른 화면에서 팀을 나갔거나, 마지막 사람이 나가 팀이 지워짐)
        onTeamChanged(tr('팀 정보가 바뀌었어요.'))
      } else {
        setLoadError(result.message)
      }
    }
    load()
    // 다음 요청이 시작되거나 창을 닫을 때 cancelled 를 바꿔 늦은 답이 이전 달력을 되살리지 못하게 해요.
    return () => {
      cancelled = true
    }
  }, [viewMonth, team.id, reloadKey, membersRevision, onMembers, onTeamChanged])

  // 다른 탭이나 창을 보다가 이 탭으로 돌아오면 보고 있는 달을 다시 받아 온다.
  // 그사이 팀원이 일정을 넣거나 라벨을 바꿨을 수 있다. 예전에는 메뉴를 옮기거나 새로고침해야만 보였다 (독립 리뷰 C8)
  useWhenBack(() => setReloadKey((n) => n + 1), true)

  // showMonth 는 보고 싶은 연월을 받아요. 이번 달이면 오늘을, 다른 달이면 1일을 고르고 상세 보기는 닫아요.
  function showMonth(nextYear: number, nextMonth: number) {
    const key = monthKey(nextYear, nextMonth)
    if (key === viewMonth) {
      // 이미 보고 있는 달에서 "오늘"을 누르면 그 달을 다시 받아 온다 (달이 그대로면 위의 불러오기가 저절로 다시 돌지 않는다)
      setReloadKey((n) => n + 1)
    }
    // 누른 순간의 한국 날짜로 다시 계산한다. 화면을 켜 둔 채 자정을 넘기면 이전 선택일은 어제 날짜일 수 있다 (Codex 3차)
    const now = todayKey()
    setSelected(now.startsWith(key) ? now : `${key}-01`)
    setSelectedEventId(null)
  }

  // 갱신 요청이 실패해도 내보낸 팀원의 일정을 다시 표시하지 않는다.
  const shown = data?.revision === membersRevision && data.calendar.month === viewMonth ? data.calendar : null

  // 한 팀원의 그 날짜 라벨 (없으면 undefined)
  // labelOnMember 는 한 회원이 가진 라벨의 종류와 날짜별 라벨 기록을 맞춰 실제 라벨 이름과 색을 찾아요.
  function labelOnMember(member: MemberMonth, key: string) {
    return labelOn(member.labels, member.dayLabels, key, 'team')
  }

  const events = useMemo<CalendarEvent[]>(() => teamEvents(shown?.members ?? []), [shown])
  const categories = useMemo<CalendarCategoryConfig[]>(
    () => [...teamCategories(shown?.members ?? []), noLabelCategory()], [shown]
  )

  // 화면에 표시할 회원 정보를 만들 때 로그인 번호와 같은지 비교해서 나와 동료를 구분해요.
  const members = useMemo<MemberConfig[]>(() => {
    if (shown === null) return []
    return shown.members.map((member, index) =>
      memberFromUser({ id: member.userId, nickname: member.nickname }, index, member.userId === meId)
    )
  }, [shown, meId])

  // 캘린더 부품들(MonthView 등)이 이 팀의 라벨·팀원 색을 쓰게 한다
  setCalendarConfig(categories, members)

  // slicesForDay 는 선택한 날의 구간만 모아요. 날짜별 일정과 하루 기준을 받아 부담 정도와 색도 정해요.
  const dayEvents = slicesForDay(events, selected)
  const daySummary = calculateDaySpoons(events, selected, dailyCapacity)
  const dayTone = getSpoonMeterTone(daySummary, dailyCapacity)
  // 사용량에서 회복량을 빼고 소수 첫째 자리로 반올림해요. 회복이 더 크면 음수로, 그 밖에는 기준과 함께 표시해요.
  const netStress = Math.round((daySummary.drain - daySummary.recovery) * 10) / 10
  const spoonLabel =
    netStress < 0
      ? `-${formatSpoonCount(Math.abs(netStress))}`
      : `${formatSpoonCount(daySummary.netLoad)}/${dailyCapacity}`
  // 번호가 비면 상세를 닫아요. 선택된 번호가 현재 목록에 있는지도 찾아 해당 팀원과 짝지어요.
  const selectedEvent = selectedEventId === null ? null : (events.find((ev) => ev.id === selectedEventId) ?? null)
  const selectedEventMember = selectedEvent ? members.find((m) => selectedEvent.members?.includes(m.id)) : undefined

  // 이전 달은 -1, 다음 달은 1이에요. 전체 개월 수를 12로 나눈 몫과 나머지라 12월에서 1월로 갈 때 연도도 바뀌어요.
  const moveMonth = (delta: number) => {
    const total = year * 12 + month + delta
    showMonth(Math.floor(total / 12), total % 12)
  }

  // 오늘 버튼은 누르는 순간의 날짜를 새로 읽어요. slice(5, 7) 은 두 자리 월을 꺼내요.
  const goToday = () => {
    const now = todayKey()
    showMonth(Number(now.slice(0, 4)), Number(now.slice(5, 7)) - 1)
  }

  // dayPanel 은 일정 한 건을 골랐으면 상세를, 고르지 않았으면 그날의 팀원별 라벨과 일정 목록을 보여 줘요.
  // ScheduleDetails 에 readOnly 를 넘겨 읽기 전용으로 쓰고 "일정 목록으로"를 누르면 선택한 번호를 비워요.
  // 오른쪽(좁은 화면에서는 아래) 날짜 패널. 내 캘린더의 오른쪽 일정 패널과 같은 결로
  const dayPanel = (
    <div className="flex flex-col gap-gutter-md p-gutter-lg">
      {selectedEvent !== null ? (
        <>
          <button
            type="button"
            onClick={() => setSelectedEventId(null)}
            className="inline-flex items-center gap-1 self-start px-2.5 py-1 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high font-label text-label-sm transition-colors"
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              arrow_back
            </span>
            <span>{tr('돌아가기')}</span>
          </button>

          <div className="flex flex-col gap-1">
            <h3 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface text-balance">
              {selectedEvent.title}
            </h3>
            <p className="font-mono text-mono-md text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
              {formatEventSchedule(selectedEvent)}
            </p>
            <ScheduleDetails event={selectedEvent} readOnly />
          </div>

          <div className="flex flex-wrap items-center gap-1.5">
            <span className={`inline-flex items-center gap-1 px-3 py-1 rounded-full font-label text-label-sm ${getEventColorClasses(selectedEvent).badge}`}>
              <span className="material-symbols-outlined text-[15px]" aria-hidden="true">
                {selectedEvent.icon}
              </span>
              <span>
                {selectedEvent.isAllDay ? tr('종일') : tr('{0} 이슬', formatSignedSpoons(selectedEvent.spoons))}
              </span>
            </span>
            {selectedEventMember && (
              <span className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-sm text-light-on-surface dark:text-dark-on-surface">
                {selectedEventMember.name}
              </span>
            )}
            {selectedEvent.privateToMe && (
              <span className="inline-flex items-center gap-1 px-2.5 py-1 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
                  lock
                </span>
                {selectedEvent.members?.[0] === String(meId) ? tr('나만 보기') : tr('비공개 일정')}
              </span>
            )}
          </div>

          <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            {tr('일정을 고치거나 지우려면 팀 달력으로 돌아가 내 일정을 열어 주세요.')}
          </p>
        </>
      ) : (
        <>
          <div>
            <p className="font-label text-label-sm tracking-wider text-light-primary dark:text-dark-primary">
              {tr('선택한 날짜')}
            </p>
            <h3 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface tabular-nums">
              {formatMonthDay(selected)}
            </h3>
          </div>

          <div className="px-3 py-2 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex items-center justify-between gap-2">
            <span className={`font-label text-label-sm ${dayTone.textClass}`}>{dayTone.label}</span>
            <div className="flex items-center gap-2">
              <div className="w-16 h-1.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden">
                <div
                  className={`h-full rounded-full transition-all duration-surface-enter ${dayTone.barGradientClass}`}
                  style={{ width: `${daySummary.percent}%` }}
                />
              </div>
              <span className={`font-mono text-mono-sm tabular-nums ${dayTone.textClass}`}>{spoonLabel}</span>
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {tr('팀 날짜 라벨')}
            </span>
            <div className="flex flex-col gap-1">
              {shown?.members.map((member) => {
                // 지금 그릴 팀원의 라벨과 색을 찾아요. find 가 찾지 못한 경우를 위해 아래에서는 표시를 구분해요.
                const label = labelOnMember(member, selected)
                const category = label ? categories.find((c) => c.id === teamCategoryId(label)) : undefined
                const memberConfig = members.find((m) => m.id === String(member.userId))
                return (
                  <div
                    key={member.userId}
                    className="flex items-center justify-between gap-2 px-2.5 py-1.5 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant"
                  >
                    <span className="flex items-center gap-2 min-w-0">
                      <span
                        className={`inline-flex items-center justify-center w-6 h-6 rounded-full font-label text-label-sm shrink-0 ${memberConfig?.badgeClass ?? ''}`}
                      >
                        {memberConfig?.avatarText}
                      </span>
                      <span className="font-body text-body-sm text-light-on-surface dark:text-dark-on-surface truncate">
                        {member.nickname}
                      </span>
                    </span>
                    {label && category ? (
                      <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full bg-light-surface-container dark:bg-dark-surface-container-high font-label text-label-sm text-light-on-surface dark:text-dark-on-surface shrink-0">
                        <span className={`w-2 h-2 rounded-sm ${category.swatchClass}`} aria-hidden="true" />
                        {category.label}
                      </span>
                    ) : (
                      <span className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant shrink-0">
                        {tr('라벨 없음')}
                      </span>
                    )}
                  </div>
                )
              })}
            </div>
          </div>

          <div className="flex flex-col gap-1.5">
            <span className="font-label text-label-sm tracking-wider text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {tr('일정')}
            </span>
            <p className="m-0 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {tr('팀 달력은 팀원 각자의 일정을 모아 보여 줘요. 내 달력에 일정을 넣으면 팀원에게도 함께 보여요.')}
            </p>
            {dayEvents.length === 0 ? (
              <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                {tr('{0}에는 예정된 일정이 없습니다.', formatMonthDay(selected))}
              </p>
            ) : (
              <div className="flex flex-col gap-2">
                {dayEvents.map((slice) => {
                  // 이 날에 걸친 구간에서 원래 일정과 소유자를 읽어요. 줄을 누르면 해당 일정 번호가 선택돼 상세가 열려요.
                  const ev = slice.event
                  const colorClasses = getEventColorClasses(ev)
                  const memberConfig = members.find((m) => ev.members?.includes(m.id))
                  return (
                    <button
                      key={ev.id}
                      type="button"
                      onClick={() => setSelectedEventId(ev.id)}
                      className="w-full text-left p-3 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant hover:border-light-ink/40 dark:hover:border-dark-ink/40 transition-colors flex items-start justify-between gap-2"
                    >
                      <div className="flex flex-col gap-1 min-w-0">
                        <span className={`inline-flex self-start px-2 py-0.5 rounded-full font-label text-label-sm ${colorClasses.badge}`}>
                          {getCalendarLabel(ev)}
                        </span>
                        <p className="font-title text-title-sm text-light-on-surface dark:text-dark-on-surface truncate">
                          {ev.title}
                        </p>
                        <span className="font-mono text-mono-sm text-light-on-surface-variant dark:text-dark-on-surface-variant tabular-nums">
                          {formatSliceTime(slice)}
                        </span>
                      </div>
                      {memberConfig && (
                        <span
                          title={memberConfig.name}
                          className={`inline-flex items-center justify-center w-6 h-6 rounded-full font-label text-label-sm shrink-0 mt-0.5 ${memberConfig.badgeClass}`}
                        >
                          {memberConfig.avatarText}
                        </span>
                      )}
                    </button>
                  )
                })}
              </div>
            )}
          </div>
        </>
      )}
    </div>
  )

  // 여기가 최종 화면이에요. 맨 위에는 달 이동, 그 아래에는 실패 시 재시도나 불러오는 중 안내가 있어요.
  // 자료가 도착하면 MonthView 에 위 계산 결과를 넘기고, 넓으면 오른쪽, 좁으면 아래에 같은 dayPanel 과 팀 정보를 놓아요.
  return (
    <div className="flex flex-col gap-3 md:flex-1 md:min-h-0">
      {/* 새 화면과 같은 머리: 달 이름과 팀 이름, 이전/오늘/다음 */}
      <div className="flex flex-col gap-3 md:flex-row md:items-center md:justify-between md:flex-wrap md:pr-24">
        <div className="flex items-center gap-2 min-w-0 pr-24 md:pr-0">
          <h2 className="font-headline text-headline-md text-light-on-surface dark:text-dark-on-surface tabular-nums whitespace-nowrap">
            {tr('{0}년 {1}월', year, month + 1)}
          </h2>
          <span className="inline-flex min-w-0 items-center gap-1 px-2.5 py-1 rounded-full bg-light-surface-container dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant font-label text-label-sm text-light-on-surface dark:text-dark-on-surface max-w-[180px]">
            <span className="material-symbols-outlined text-[14px]" aria-hidden="true">
              groups
            </span>
            <span className="truncate">{team.name}</span>
          </span>
        </div>
        <div className="flex items-center gap-1 whitespace-nowrap">
          <button
            type="button"
            onClick={() => onAddEvent(selected)}
            className="inline-flex items-center gap-1 px-3 min-h-[34px] rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors mr-1"
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              add
            </span>
            {tr('내 일정 추가')}
          </button>
          <button
            type="button"
            onClick={() => moveMonth(-1)}
            aria-label={tr('이전 달')}
            className="inline-flex items-center justify-center w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
          >
            <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
              chevron_left
            </span>
          </button>
          <button
            type="button"
            onClick={goToday}
            className="inline-flex items-center justify-center px-3 min-h-[34px] rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover transition-colors"
          >
            {tr('오늘')}
          </button>
          <button
            type="button"
            onClick={() => moveMonth(1)}
            aria-label={tr('다음 달')}
            className="inline-flex items-center justify-center w-9 h-9 rounded-full text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high transition-colors"
          >
            <span className="material-symbols-outlined text-[20px]" aria-hidden="true">
              chevron_right
            </span>
          </button>
        </div>
      </div>

      {/* 받아 오지 못했으면 까닭과 "다시 시도" */}
      {loadError !== '' && (
        <div className="flex items-center justify-between gap-2 px-3 py-2 rounded-md bg-light-error-container dark:bg-dark-error-container text-light-on-error-container dark:text-dark-on-error-container font-label text-label-sm">
          <p className="m-0" role="alert">
            {loadError}
          </p>
          <button type="button" className="underline" onClick={() => setReloadKey((n) => n + 1)}>
            {tr('다시 시도')}
          </button>
        </div>
      )}
      {shown === null && loadError === '' && (
        <p className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">{tr('불러오는 중...')}</p>
      )}

      {shown !== null && (
        <div className="flex flex-col md:flex-row md:flex-1 md:min-h-0 rounded-lg border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-lowest overflow-hidden">
          <div className="flex-1 min-w-0 flex flex-col min-h-[520px] md:min-h-0">
            <MonthView
              teamMembers={members}
              showHolidays={showHolidays}
              selectedDate={selected}
              onSelectDate={(iso) => {
                // 날짜를 고르면 상세 선택 번호를 비워 그날의 전체 목록으로 돌아가요.
                setSelected(iso)
                setSelectedEventId(null)
              }}
              events={events}
              dailyCapacity={dailyCapacity}
              selectedEventId={selectedEventId}
              onSelectEvent={(ev, visibleDate) => {
                // 기간 일정의 표시 중간을 눌렀다면 처음 시작한 날보다 방금 누른 날짜를 우선해 보여 줘요.
                if (visibleDate) setSelected(visibleDate)
                setSelectedEventId(ev.id)
              }}
              onCreateOnDate={(iso) => onAddEvent(iso)}
              onOpenScheduleForDate={setSelected}
              flushBottom
            />
          </div>

          <aside
            aria-label={tr('선택한 날짜 팀 일정')}
            className="hidden md:flex flex-col w-[280px] lg:w-[320px] shrink-0 border-l border-light-outline-variant dark:border-dark-outline-variant overflow-y-auto bg-light-surface-container-low dark:bg-dark-surface-container-low"
          >
            {dayPanel}
            <div className="mt-auto border-t border-light-outline-variant dark:border-dark-outline-variant p-3">{infoSlot}</div>
          </aside>

          <div className="md:hidden border-t border-light-outline-variant dark:border-dark-outline-variant">
            {dayPanel}
            {infoSlot}
          </div>
        </div>
      )}
    </div>
  )
}

export default TeamPage
