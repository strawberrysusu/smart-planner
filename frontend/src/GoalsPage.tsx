// 이 파일 한눈에 보기: GoalsPage.tsx
// ==========================================================================
// [목표 하나를 만들고 완료하기까지]
// PlannerApp에서 '목표'를 열면 이 컴포넌트가 내 목록을 요청해요. 'Java 책 1장 읽기'를 적고
// 목표 만들기를 누르면 create → change → POST /api/goals 순서로 저장을 부탁해요.
// 서버가 새 목록을 돌려주면 입력 칸을 비우고, 체크하면 toggle이 그 목표만 완료로 바꿔 달라고 해요.
// 화면의 정렬과 D-day 문구 계산은 goals.ts에서 해요.
//
// [처음 코드를 읽는 순서]
// 맨 아래의 '목표 만들기'를 먼저 찾아보세요. 이 버튼이 들어 있는 form의 onSubmit에 create가
// 연결돼요. 위쪽의 입력값(title), 중간의 저장 요청(change), 아래쪽의 표시(goals.map)가 한 흐름이에요.
// ==========================================================================

// React는 바뀐 값에 맞춰 화면을 다시 그려 줘요. import type으로 가져온 Goal은 한 건,
// GoalList는 목표들과 글자 수·개수 제한을 함께 받은 답의 모양이에요.
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api } from './api'
import { dDayKind, dDayText, goalDateText, msUntilNextSeoulMidnight, sortGoals } from './goals'
import { seoulTodayNow } from './koreaTime'
import { letterLimit } from './letters'
import type { Goal, GoalList } from './types'
import { tr } from './i18n'

// 이 화면을 연 쪽에서 닫는 방법을 넘겨줘요. onBack은 매개변수 없이 호출하는 함수예요.
type Props = {
  onBack: () => void
}

// 목표 (메뉴 > 목표). 이루고 싶은 것을 적고, 날짜를 정해 두면 며칠 남았는지(D-day) 보여 준다.
// 다 하면 체크하고, 필요 없으면 지운다. 순서는 안 한 것 먼저(날짜가 가까운 것부터), 다 한 것은 아래
function GoalsPage({ onBack }: Props) {
  // useState가 기억한 값이 data, 바꾸는 함수가 setData예요. 처음의 null은 '아직 모름'이에요.
  // 요청이 성공해 받은 goals가 빈 배열인 경우는 '목표가 0개'라서 표시 문장이 달라요.
  const [data, setData] = useState<GoalList | null>(null)
  const [loadError, setLoadError] = useState('')
  // 입력 칸에 쓰는 제목과 날짜는 서버가 돌려준 목록과 따로 기억해요. 저장에 실패해도 남아 있어야 해요.
  const [title, setTitle] = useState('')
  const [targetDate, setTargetDate] = useState('')
  // 서버에 보내는 동안 true. 버튼과 입력을 막는다
  const [busy, setBusy] = useState(false)
  const heading = useRef<HTMLHeadingElement>(null)
  const titleInput = useRef<HTMLInputElement>(null)
  const creating = useRef(false)

  useLayoutEffect(() => {
    heading.current?.focus()
  }, [])

  useLayoutEffect(() => {
    if (!busy && creating.current) {
      creating.current = false
      ;(titleInput.current ?? heading.current)?.focus()
    } else if (document.activeElement === document.body) {
      heading.current?.focus()
    }
  }, [busy, data])

  useEffect(() => {
    function handleKey(event: KeyboardEvent) {
      if (event.defaultPrevented || event.isComposing || event.keyCode === 229) return
      if (event.key === 'Escape') {
        event.preventDefault()
        onBack()
      } else if (event.key === 'Tab') {
        const dialog = heading.current?.closest('[role="dialog"]')
        if (!dialog) return
        const controls = dialog.querySelectorAll<HTMLElement>('button:not(:disabled), input:not(:disabled)')
        const first = controls[0]
        const last = controls[controls.length - 1]
        if (!dialog.contains(document.activeElement) || document.activeElement === heading.current ||
            document.activeElement === (event.shiftKey ? first : last)) {
          event.preventDefault()
          ;(event.shiftKey ? last : first)?.focus()
        }
      }
    }
    window.addEventListener('keydown', handleKey)
    return () => window.removeEventListener('keydown', handleKey)
  }, [onBack])
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')
  // 목록을 다시 받아 오고 싶을 때 1 늘린다 (다른 탭에서 목표가 바뀐 것을 알았을 때)
  const [reloadKey, setReloadKey] = useState(0)
  // 목록을 받아 오거나 바꾸는 요청마다 1 늘리는 번호. 늦게 온 답이 그 뒤에 보낸 요청의 답을 덮지 않게 한다
  // useRef는 다시 그려도 유지할 값을 .current에 둬요. 이 번호 자체를 바꿔도 화면을 다시 그리진 않아요.
  const latest = useRef(0)
  // 오늘 날짜 (한국). D-day 는 이 날짜로 센다 (컴퓨터의 시간대가 달라도 같다).
  // 예전에는 화면을 그릴 때만 구해서, 목표 화면을 열어 둔 채 한국 자정이 지나도 무엇을 누르기 전까지 "D-1"이 그대로였다 (Codex 3차 2번)
  // 함수 이름만 넘겨서 처음 이 화면을 만들 때 오늘을 한 번 계산하게 해요.
  const [today, setToday] = useState(seoulTodayNow)

  // 한국 자정이 지나면 오늘 날짜를 다시 구한다.
  // 1. 타이머: 다음 자정 1초 뒤에 한 번 (그리고 그다음 자정을 또 예약한다)
  // 2. 다른 탭에 있다가 돌아오거나(visibilitychange) 창을 다시 누르면(focus): 브라우저는 숨은 탭의 타이머를 늦추고,
  //    컴퓨터가 잠자는 동안에는 타이머가 멈추므로, 돌아온 순간에도 다시 구한다. 날짜가 그대로면 React 는 다시 그리지 않는다
  // useEffect는 화면을 그린 뒤 실행할 일을 등록해요. 끝의 []가 비어 있어서 제목을 칠 때마다
  // 같은 타이머를 추가하지 않아요. 다른 탭에서 돌아왔을 때를 위한 별도 처리도 같이 준비해요.
  useEffect(() => {
    let timer = 0
    function refresh() {
      setToday(seoulTodayNow())
    }
    function schedule() {
      // setTimeout은 정한 시간 뒤 한 번 실행돼요. 그때 오늘을 갱신한 뒤 다음 자정도 새로 예약해요.
      timer = window.setTimeout(() => {
        refresh()
        schedule()
      }, msUntilNextSeoulMidnight(new Date()) + 1000)
    }
    function onVisible() {
      if (document.visibilityState === 'visible') {
        refresh()
      }
    }
    schedule()
    document.addEventListener('visibilitychange', onVisible)
    window.addEventListener('focus', refresh)
    // 이 안의 함수는 목표 화면을 닫을 때 실행돼요. 시계와 브라우저에 등록한 두 동작을 정리해요.
    return () => {
      window.clearTimeout(timer)
      document.removeEventListener('visibilitychange', onVisible)
      window.removeEventListener('focus', refresh)
    }
  }, [])

  // 목록을 처음 열 때와 reloadKey가 바뀔 때 GET으로 다시 읽어요. 아래쪽의 [reloadKey]가 기준이에요.
  useEffect(() => {
    let cancelled = false
    // ++를 앞에 쓰면 1을 더한 뒤 그 번호를 mine에 담아요. 요청 중 더 새 요청이 출발했는지 비교할 수 있어요.
    const mine = ++latest.current
    async function load() {
      // await는 답이 올 때까지 이 함수의 다음 줄을 기다려요. 화면을 닫은 뒤 도착했거나
      // 더 새로운 요청이 시작된 뒤라면 아래 return으로 나가서 지금 목록을 덮지 않아요.
      const result = await api<GoalList>('GET', '/api/goals')
      if (cancelled || mine !== latest.current) {
        return
      }
      if (result.ok && result.data !== null) {
        setData(result.data)
        setLoadError('')
      } else {
        setLoadError(result.message)
      }
    }
    load()
    return () => {
      cancelled = true
    }
  }, [reloadKey])

  // 목표 바꾸기(만들기, 다 했음, 지우기)를 보내고, 성공하면 서버가 돌려준 내 목표 전부로 바꾼다. 성공하면 true
  // method는 만들기(POST), 고치기(PUT), 지우기(DELETE) 중 하나예요. path는 주소,
  // body는 보낼 내용, done은 성공했을 때만 보여 줄 문장이에요.
  async function change(method: 'POST' | 'PUT' | 'DELETE', path: string, body: unknown, done: string) {
    const mine = ++latest.current
    setBusy(true)
    setError('')
    setStatus('')
    const result = await api<GoalList>(method, path, body)
    setBusy(false)
    if (mine !== latest.current) {
      return false
    }
    // 변경 후 서버가 보내 준 전체 목록을 새 화면의 기준으로 삼아요.
    // true를 돌려줘야 호출한 쪽도 성공을 알고 입력 칸을 비울 수 있어요.
    if (result.ok && result.data !== null) {
      setData(result.data)
      setStatus(done)
      return true
    }
    setError(result.message)
    // 404(이미 지워진 목표), 409(같은 이름, 20개)는 다른 탭에서 목표가 바뀌었을 수 있다. 목록을 새로 받아 온다
    if ((result.status === 404 || result.status === 409) && result.code !== ACCOUNT_CHANGED) {
      // (n) => n + 1은 직전 값을 받아 1을 더해요. 이 변화로 위 목록 조회가 다시 실행돼요.
      // 계정이 바뀐 경우에는 App이 처리하므로 이 회원의 목록을 다시 요청하지 않아요.
      setReloadKey((n) => n + 1)
    }
    return false
  }

  // 새 목표 입력 폼을 제출하면 실행돼요. preventDefault가 브라우저의 기본 새로고침을 막아요.
  // trim한 값은 성공 문구에 쓰고, 서버에는 입력한 제목과 날짜를 함께 보내요.
  async function create(event: { preventDefault: () => void }) {
    event.preventDefault()
    creating.current = true
    const sentTitle = title.trim()
    const ok = await change('POST', '/api/goals', { title, targetDate }, tr('\'{0}\' 목표를 만들었어요.', sentTitle))
    if (ok) {
      setTitle('')
      setTargetDate('')
    }
  }

  // 체크하면 !가 완료 여부를 뒤집어요. 예를 들어 7번 목표가 아직 안 끝났으면
  // /api/goals/7/done에 { done: true }를 보내요. 다시 누르면 false를 보내요.
  async function toggle(goal: Goal) {
    const next = !goal.done
    await change(
      'PUT',
      `/api/goals/${goal.id}/done`,
      { done: next },
      next ? tr('\'{0}\' 목표를 다 했어요. 축하해요!', goal.title) : tr('\'{0}\' 목표를 아직 안 한 것으로 돌렸어요.', goal.title),
    )
  }

  // 사용자가 확인 창에서 취소하면 바로 돌아가요. 지울 대상은 주소에 있으므로 보낼 본문이 없어요.
  async function remove(goal: Goal) {
    if (!window.confirm(tr('\'{0}\' 목표를 지울까요?', goal.title))) {
      return
    }
    await change('DELETE', `/api/goals/${goal.id}`, undefined, tr('\'{0}\' 목표를 지웠어요.', goal.title))
  }

  // 목록을 다시 그릴 때마다 정렬해요. 서버가 준 한도에 다다르면 생성 양식 대신 개수 안내가 나와요.
  const goals = data === null ? [] : sortGoals(data.goals)
  const full = data !== null && data.goals.length >= data.limit

  // 아래 JSX에서 {조건 && (...)}는 조건을 만족할 때만 표시해요. 목록 조회 실패와 저장 실패는
  // 서로 다른 곳에 보여 줘요. goals.map은 목표마다 한 줄씩 만들어요. key는 순서를 바꿔도
  // React가 어떤 줄인지 알아볼 수 있는 고유 번호예요. 완료 칸의 onChange가 toggle을 불러요.
  // 새 목표 쪽의 {...letterLimit(...)}은 글자 수와 한글 입력을 처리할 함수들을 묶어서 붙여요.
  return (
    <>
      <div className="page-head">
        <div className="page-head-stack">
          <button type="button" className="back-link" onClick={onBack}>
            {tr('돌아가기')}
          </button>
          <h1 ref={heading} tabIndex={-1}>{tr('목표')}</h1>
        </div>
      </div>
      <p className="sub">{tr('이루고 싶은 것을 적고 날짜를 정해 두면 며칠 남았는지 보여 줘요. 다 하면 체크해 주세요.')}</p>

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">{tr('불러오는 중...')}</p>}

      {data !== null && (
        <div className="goals">
          <section className="panel" aria-labelledby="goal-list-title">
            <h2 id="goal-list-title">
              {tr('내 목표 ')}
              <span className="sub small">
                {data.goals.length} / {data.limit}
              </span>
            </h2>
            {goals.length === 0 && <p className="sub small">{tr('아직 목표가 없어요. 아래에서 만들어 주세요.')}</p>}
            {error !== '' && (
              <p className="error" role="alert">
                {error}
              </p>
            )}
            <p className="status" role="status">
              {status}
            </p>
            <ul className="goal-list">
              {goals.map((goal) => (
                <li key={goal.id} className={goal.done ? 'done' : undefined}>
                  <label className="check goal-check">
                    <input type="checkbox" checked={goal.done} disabled={busy} onChange={() => toggle(goal)} />
                    <span className="goal-title">{goal.title}</span>
                  </label>
                  <span className="goal-when">
                    {goal.done ? (
                      <span className="dday done">{tr('다 했어요')}</span>
                    ) : (
                      goal.targetDate !== null && (
                        <span className={`dday ${dDayKind(goal.targetDate, today)}`}>{dDayText(goal.targetDate, today)}</span>
                      )
                    )}
                    <span className="sub small">
                      {goal.targetDate !== null ? goalDateText(goal.targetDate, today) : tr('날짜 없음')}
                    </span>
                  </span>
                  <button
                    type="button"
                    className="text-button danger"
                    aria-label={tr('{0} 지우기', goal.title)}
                    disabled={busy}
                    onClick={() => remove(goal)}
                  >
                    {tr('지우기')}
                  </button>
                </li>
              ))}
            </ul>
          </section>

          <section className="panel" aria-labelledby="goal-new-title">
            <h2 id="goal-new-title">{tr('새 목표')}</h2>
            {full ? (
              <p className="sub small">{tr('목표는 {0}개까지 만들 수 있어요. 새로 만들려면 하나를 지워 주세요.', data.limit)}</p>
            ) : (
              <form className="goal-new" onSubmit={create} noValidate>
                <label>
                  {tr('목표 ({0}자 이하)', data.titleMax)}
                  <input
                    ref={titleInput}
                    type="text"
                    value={title}
                    placeholder={tr('예: 토익 900점, 매일 30분 걷기')}
                    disabled={busy}
                    {...letterLimit(title, data.titleMax, setTitle)}
                  />
                </label>
                <label>
                  {tr('목표 날짜 (없어도 돼요)')}
                  <input type="date" value={targetDate} disabled={busy} onChange={(event) => setTargetDate(event.target.value)} />
                </label>
                <button type="submit" className="btn-primary" disabled={busy}>
                  {tr('목표 만들기')}
                </button>
              </form>
            )}
          </section>
        </div>
      )}
    </>
  )
}

export default GoalsPage
