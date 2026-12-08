import { useEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api } from './api'
import { dDayKind, dDayText, goalDateText, sortGoals } from './goals'
import { seoulTodayNow } from './koreaTime'
import type { Goal, GoalList } from './types'

type Props = {
  onBack: () => void // "← 메뉴로"
}

// 목표 (메뉴 > 목표). 이루고 싶은 것을 적고, 날짜를 정해 두면 며칠 남았는지(D-day) 보여 준다.
// 다 하면 체크하고, 필요 없으면 지운다. 순서는 안 한 것 먼저(날짜가 가까운 것부터), 다 한 것은 아래
function GoalsPage({ onBack }: Props) {
  const [data, setData] = useState<GoalList | null>(null)
  const [loadError, setLoadError] = useState('')
  const [title, setTitle] = useState('')
  const [targetDate, setTargetDate] = useState('')
  // 서버에 보내는 동안 true. 버튼과 입력을 막는다
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')
  // 목록을 다시 받아 오고 싶을 때 1 늘린다 (다른 탭에서 목표가 바뀐 것을 알았을 때)
  const [reloadKey, setReloadKey] = useState(0)
  // 목록을 받아 오거나 바꾸는 요청마다 1 늘리는 번호. 늦게 온 답이 그 뒤에 보낸 요청의 답을 덮지 않게 한다
  const latest = useRef(0)

  useEffect(() => {
    let cancelled = false
    const mine = ++latest.current
    async function load() {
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
    if (result.ok && result.data !== null) {
      setData(result.data)
      setStatus(done)
      return true
    }
    setError(result.message)
    // 404(이미 지워진 목표), 409(같은 이름, 20개)는 다른 탭에서 목표가 바뀌었을 수 있다. 목록을 새로 받아 온다
    if ((result.status === 404 || result.status === 409) && result.code !== ACCOUNT_CHANGED) {
      setReloadKey((n) => n + 1)
    }
    return false
  }

  async function create(event: { preventDefault: () => void }) {
    event.preventDefault()
    const sentTitle = title.trim()
    const ok = await change('POST', '/api/goals', { title, targetDate }, `'${sentTitle}' 목표를 만들었어요.`)
    if (ok) {
      setTitle('')
      setTargetDate('')
    }
  }

  async function toggle(goal: Goal) {
    const next = !goal.done
    await change(
      'PUT',
      `/api/goals/${goal.id}/done`,
      { done: next },
      next ? `'${goal.title}' 목표를 다 했어요. 축하해요!` : `'${goal.title}' 목표를 아직 안 한 것으로 돌렸어요.`,
    )
  }

  async function remove(goal: Goal) {
    if (!window.confirm(`'${goal.title}' 목표를 지울까요?`)) {
      return
    }
    await change('DELETE', `/api/goals/${goal.id}`, undefined, `'${goal.title}' 목표를 지웠어요.`)
  }

  // D-day 는 한국 날짜로 센다 (컴퓨터의 시간대가 달라도 같다)
  const today = seoulTodayNow()
  const goals = data === null ? [] : sortGoals(data.goals)
  const full = data !== null && data.goals.length >= data.limit

  return (
    <>
      <div className="page-head">
        <div className="page-head-stack">
          <button type="button" className="text-button back-link" onClick={onBack}>
            ← 메뉴로
          </button>
          <h1>목표</h1>
        </div>
      </div>
      <p className="sub">이루고 싶은 것을 적고 날짜를 정해 두면 며칠 남았는지 보여 줘요. 다 하면 체크해 주세요.</p>

      {loadError !== '' && (
        <p className="error" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && <p className="sub">불러오는 중...</p>}

      {data !== null && (
        <div className="goals">
          <section className="panel" aria-labelledby="goal-list-title">
            <h2 id="goal-list-title">
              내 목표{' '}
              <span className="sub small">
                {data.goals.length} / {data.limit}
              </span>
            </h2>
            {goals.length === 0 && <p className="sub small">아직 목표가 없어요. 아래에서 만들어 주세요.</p>}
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
                      <span className="dday done">다 했어요</span>
                    ) : (
                      goal.targetDate !== null && (
                        <span className={`dday ${dDayKind(goal.targetDate, today)}`}>{dDayText(goal.targetDate, today)}</span>
                      )
                    )}
                    <span className="sub small">
                      {goal.targetDate !== null ? goalDateText(goal.targetDate, today) : '날짜 없음'}
                    </span>
                  </span>
                  <button
                    type="button"
                    className="text-button danger"
                    aria-label={`${goal.title} 지우기`}
                    disabled={busy}
                    onClick={() => remove(goal)}
                  >
                    지우기
                  </button>
                </li>
              ))}
            </ul>
          </section>

          <section className="panel" aria-labelledby="goal-new-title">
            <h2 id="goal-new-title">새 목표</h2>
            {full ? (
              <p className="sub small">목표는 {data.limit}개까지 만들 수 있어요. 새로 만들려면 하나를 지워 주세요.</p>
            ) : (
              <form className="goal-new" onSubmit={create} noValidate>
                <label>
                  목표 ({data.titleMax}자 이하)
                  <input
                    type="text"
                    value={title}
                    maxLength={data.titleMax}
                    placeholder="예: 토익 900점, 매일 30분 걷기"
                    disabled={busy}
                    onChange={(event) => setTitle(event.target.value)}
                  />
                </label>
                <label>
                  목표 날짜 (없어도 돼요)
                  <input type="date" value={targetDate} disabled={busy} onChange={(event) => setTargetDate(event.target.value)} />
                </label>
                <button type="submit" className="btn-primary" disabled={busy}>
                  목표 만들기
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
