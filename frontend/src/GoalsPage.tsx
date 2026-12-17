import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { ACCOUNT_CHANGED, api } from './api'
import { dDayKind, dDayText, goalDateText, msUntilNextSeoulMidnight, sortGoals } from './goals'
import { seoulTodayNow } from './koreaTime'
import { letterLimit } from './letters'
import type { Goal, GoalList } from './types'
import BackLink from './ui/components/BackLink'
import { confirmDialog } from './ui/confirmDialog'
import { tr } from './i18n'

type Props = {
  onBack: () => void
}

function GoalsPage({ onBack }: Props) {
  const [data, setData] = useState<GoalList | null>(null)
  const [loadError, setLoadError] = useState('')
  const [title, setTitle] = useState('')
  const [targetDate, setTargetDate] = useState('')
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
  const [reloadKey, setReloadKey] = useState(0)
  const latest = useRef(0)
  const [today, setToday] = useState(seoulTodayNow)

  useEffect(() => {
    let timer = 0
    function refresh() {
      setToday(seoulTodayNow())
    }
    function schedule() {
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
    return () => {
      window.clearTimeout(timer)
      document.removeEventListener('visibilitychange', onVisible)
      window.removeEventListener('focus', refresh)
    }
  }, [])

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
    if ((result.status === 404 || result.status === 409) && result.code !== ACCOUNT_CHANGED) {
      setReloadKey((n) => n + 1)
    }
    return false
  }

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

  async function toggle(goal: Goal) {
    const next = !goal.done
    await change(
      'PUT',
      `/api/goals/${goal.id}/done`,
      { done: next },
      next ? tr('\'{0}\' 목표를 다 했어요. 축하해요!', goal.title) : tr('\'{0}\' 목표를 아직 안 한 것으로 돌렸어요.', goal.title),
    )
  }

  async function remove(goal: Goal) {
    const confirmed = await confirmDialog({
      message: tr('\'{0}\' 목표를 지울까요?', goal.title),
      confirmLabel: tr('삭제'),
      cancelLabel: tr('취소'),
      danger: true,
    })
    if (!confirmed) {
      return
    }
    await change('DELETE', `/api/goals/${goal.id}`, undefined, tr('\'{0}\' 목표를 지웠어요.', goal.title))
  }

  const goals = data === null ? [] : sortGoals(data.goals)
  const full = data !== null && data.goals.length >= data.limit

  return (
    <>
      <div className="page-head">
        <div className="page-head-stack">
          <BackLink onClick={onBack} label={tr('돌아가기')} />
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
                    onClick={() => { void remove(goal) }}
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
