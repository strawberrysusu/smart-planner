import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { pendingRequest, type PendingRequest } from './requestIds'
import { ACCOUNT_CHANGED, api } from './api'
import { ddayBadgeClass, type DDayTone } from './dday'
import { dDayKind, dDayText, goalDateText, msUntilNextSeoulMidnight, sortGoals } from './goals'
import { seoulTodayNow } from './koreaTime'
import { letterLimit } from './letters'
import type { Goal, GoalList, TeamBrief } from './types'
import BackLink from './ui/components/BackLink'
import ShareToggle, { ShareWithTeams } from './ui/components/ShareToggle'
import { confirmDialog } from './ui/confirmDialog'
import { tr } from './i18n'
import './GoalsPage.css'

const PANEL = 'overflow-hidden rounded-lg border border-light-outline-variant bg-light-surface-container-lowest dark:border-dark-outline-variant dark:bg-dark-surface-container-low'

type Props = {
  onBack: () => void
  teams?: TeamBrief[]
}

function GoalsPage({ onBack, teams = [] }: Props) {
  const [data, setData] = useState<GoalList | null>(null)
  const [loadError, setLoadError] = useState('')
  const [title, setTitle] = useState('')
  const [targetDate, setTargetDate] = useState('')
  const [busy, setBusy] = useState(false)
  const heading = useRef<HTMLHeadingElement>(null)
  const titleInput = useRef<HTMLInputElement>(null)
  const pending = useRef<PendingRequest<{ title: string; targetDate: string }> | null>(null)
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
    pending.current = pendingRequest(pending.current, { title, targetDate })
    const ok = await change('POST', '/api/goals', { title, targetDate, requestId: pending.current.requestId }, tr('\'{0}\' 목표를 만들었어요.', sentTitle))
    if (ok) {
      pending.current = null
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

  async function toggleShared(next: boolean) {
    await change(
      'PUT',
      '/api/goals/share',
      { shared: next, ...(next && teams.length === 1 && { teamIds: [teams[0].id] }) },
      next ? tr('목표 공유를 켰어요. 팀에 속해 있으면 팀원에게 보여요.') : tr('목표 공유를 껐어요.'),
    )
  }

  async function shareWith(teamIds: number[]) {
    await change(
      'PUT',
      '/api/goals/share',
      { shared: teamIds.length > 0, teamIds },
      teamIds.length > 0 ? tr('목표를 고른 팀에 보여 줘요.') : tr('목표 공유를 껐어요.'),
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
  const total = data?.goals.length ?? 0
  const doneCount = data?.goals.filter((goal) => goal.done).length ?? 0
  const percent = total === 0 ? 0 : Math.round((doneCount / total) * 100)

  return (
    <div className="goals">
      <header className="goals-hero">
        <BackLink onClick={onBack} label={tr('돌아가기')} />
        <p className="goals-eyebrow">
          <span className="material-symbols-outlined text-[15px]" aria-hidden="true">flag</span>
          {tr('내 목표')}
        </p>
        <h1 ref={heading} tabIndex={-1} className="goals-title">{tr('목표')}</h1>
        <p className="goals-lead">{tr('이루고 싶은 것을 적고 날짜를 정해 두면 며칠 남았는지 보여 줘요. 다 하면 체크해 주세요.')}</p>
      </header>

      {loadError !== '' && (
        <p className="m-0 rounded-md border border-light-error/30 bg-light-error-container px-4 py-3 font-body text-body-md text-light-on-error-container dark:border-dark-error/30 dark:bg-dark-error-container dark:text-dark-on-error-container" role="alert">
          {loadError}
        </p>
      )}
      {data === null && loadError === '' && (
        <div className={`${PANEL} flex flex-col gap-3 p-5`} aria-busy="true">
          <p className="m-0 font-body text-body-md text-light-on-surface-variant dark:text-dark-on-surface-variant" role="status">
            {tr('불러오는 중...')}
          </p>
          <div className="flex flex-col gap-2" aria-hidden="true">
            <span className="h-3 w-2/3 animate-pulse rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high" />
            <span className="h-3 w-1/2 animate-pulse rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high" />
          </div>
        </div>
      )}

      {data !== null && (
        <>
          <section className={`${PANEL} shrink-0`} aria-labelledby="goal-list-title">
            <div className="flex flex-col gap-4 border-b border-light-outline-variant/70 px-4 py-5 sm:px-5 dark:border-dark-outline-variant/70">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex min-w-0 items-center gap-3">
                  <span className="grid size-10 shrink-0 place-items-center rounded-full bg-light-tertiary-soft text-light-tertiary dark:bg-dark-tertiary-soft dark:text-dark-tertiary" aria-hidden="true">
                    <span className="material-symbols-outlined text-[22px]">flag</span>
                  </span>
                  <div className="min-w-0">
                    <h2 id="goal-list-title" className="m-0 font-title text-title-lg font-bold text-light-on-surface dark:text-dark-on-surface">
                      {tr('내 목표')}
                    </h2>
                    <p className="m-0 mt-0.5 font-mono text-mono-sm tabular-nums text-light-on-surface-variant dark:text-dark-on-surface-variant">
                      {data.goals.length} / {data.limit}
                    </p>
                  </div>
                </div>
                <div className="flex flex-wrap items-center gap-1.5 font-label text-label-sm">
                  {teams.length > 1 ? (
                    <ShareWithTeams
                      teams={teams}
                      teamIds={data.teamIds ?? []}
                      disabled={busy}
                      onChange={(teamIds) => { void shareWith(teamIds) }}
                    />
                  ) : (
                    <ShareToggle
                      checked={data.shared === true}
                      disabled={busy}
                      onChange={(next) => { void toggleShared(next) }}
                    />
                  )}
                  {total > 0 && (
                    <>
                      <span className="inline-flex items-center gap-1 rounded-full bg-light-tertiary-soft px-2 py-1 text-light-on-tertiary-soft dark:bg-dark-tertiary-soft dark:text-dark-on-tertiary-soft">
                        <span className="material-symbols-outlined text-[14px]" aria-hidden="true">check_circle</span>
                        {tr('완료')} <b className="font-mono tabular-nums">{doneCount}</b>
                      </span>
                      <span className="inline-flex items-center gap-1 rounded-full bg-light-surface-container px-2 py-1 text-light-on-surface-variant dark:bg-dark-surface-container-high dark:text-dark-on-surface-variant">
                        {tr('진행 중')} <b className="font-mono tabular-nums">{total - doneCount}</b>
                      </span>
                    </>
                  )}
                </div>
              </div>
              {total > 0 && (
                <div className="flex items-center gap-3">
                  <div
                    role="progressbar"
                    aria-valuenow={percent}
                    aria-valuemin={0}
                    aria-valuemax={100}
                    aria-label={tr('목표 달성률')}
                    className="h-2 flex-1 overflow-hidden rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high"
                  >
                    <div
                      className="h-full rounded-full bg-gradient-to-r from-light-tertiary to-light-primary transition-all duration-300 dark:from-dark-tertiary dark:to-dark-primary"
                      style={{ width: `${percent}%` }}
                    />
                  </div>
                  <span className="shrink-0 font-mono text-mono-sm tabular-nums text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {percent}%
                  </span>
                </div>
              )}
              {error !== '' && (
                <p className="m-0 font-body text-body-sm text-light-error dark:text-dark-error" role="alert">
                  {error}
                </p>
              )}
              <p className="m-0 empty:hidden font-body text-body-sm text-light-tertiary dark:text-dark-tertiary" role="status">
                {status}
              </p>
            </div>

            {goals.length === 0 ? (
              <div className="flex flex-col items-center gap-2 px-5 py-10 text-center">
                <span className="grid size-12 place-items-center rounded-full bg-light-surface-container text-light-on-surface-variant dark:bg-dark-surface-container-high dark:text-dark-on-surface-variant" aria-hidden="true">
                  <span className="material-symbols-outlined text-[26px]">flag</span>
                </span>
                <p className="m-0 max-w-[28ch] font-body text-body-md text-light-on-surface-variant [word-break:keep-all] dark:text-dark-on-surface-variant">
                  {tr('아직 목표가 없어요. 아래에서 만들어 주세요.')}
                </p>
              </div>
            ) : (
              <ul className="goal-list">
                {goals.map((goal) => {
                  const kind = !goal.done && goal.targetDate !== null ? dDayKind(goal.targetDate, today) : null
                  const tone: DDayTone | null = kind === null ? null : kind === 'past' ? 'overdue' : kind
                  return (
                    <li
                      key={goal.id}
                      className={`flex items-start gap-3 border-t border-light-outline-variant/60 px-4 py-4 transition-colors first:border-t-0 sm:px-5 dark:border-dark-outline-variant/60 ${
                        goal.done ? 'bg-light-surface-container-low/50 dark:bg-dark-surface-container/40' : ''
                      }`}
                    >
                      <label className="goal-check">
                        <input
                          type="checkbox"
                          className="goal-toggle"
                          checked={goal.done}
                          disabled={busy}
                          onChange={() => toggle(goal)}
                        />
                        <span
                          className={`goal-check-icon material-symbols-outlined mt-0.5 shrink-0 text-[24px] transition-colors ${
                            goal.done
                              ? 'material-symbols-filled text-light-tertiary dark:text-dark-tertiary'
                              : 'text-light-on-surface-variant hover:text-light-primary dark:text-dark-on-surface-variant dark:hover:text-dark-primary'
                          }`}
                          aria-hidden="true"
                        >
                          {goal.done ? 'check_circle' : 'radio_button_unchecked'}
                        </span>
                        <span className="flex min-w-0 flex-1 flex-col gap-1.5">
                          <span
                            className={`goal-title font-body text-body-md font-medium ${
                              goal.done
                                ? 'text-light-on-surface-variant line-through dark:text-dark-on-surface-variant'
                                : 'text-light-on-surface dark:text-dark-on-surface'
                            }`}
                          >
                            {goal.title}
                          </span>
                          <span className="flex flex-wrap items-center gap-x-2 gap-y-1">
                            {goal.done ? (
                              <span className="inline-flex items-center gap-1 rounded-full bg-light-tertiary-soft px-2 py-0.5 font-label text-label-sm text-light-on-tertiary-soft dark:bg-dark-tertiary-soft dark:text-dark-on-tertiary-soft">
                                <span className="material-symbols-outlined text-[13px]" aria-hidden="true">check</span>
                                {tr('다 했어요')}
                              </span>
                            ) : (
                              goal.targetDate !== null && tone !== null && (
                                <span className={`inline-flex items-center rounded-full px-2 py-0.5 font-mono text-[0.6875rem] font-semibold tabular-nums ${ddayBadgeClass(tone)}`}>
                                  {dDayText(goal.targetDate, today)}
                                </span>
                              )
                            )}
                            <span className="inline-flex items-center gap-1 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                              {goal.targetDate !== null && (
                                <span className="material-symbols-outlined text-[14px]" aria-hidden="true">calendar_today</span>
                              )}
                              {goal.targetDate !== null ? goalDateText(goal.targetDate, today) : tr('날짜 없음')}
                            </span>
                          </span>
                        </span>
                      </label>
                      <button
                        type="button"
                        className="danger inline-flex min-h-11 shrink-0 items-center gap-1 rounded-full px-2.5 font-label text-label-sm text-light-error transition-colors hover:bg-light-error-container dark:text-dark-error dark:hover:bg-dark-error-container/50"
                        aria-label={tr('{0} 지우기', goal.title)}
                        disabled={busy}
                        onClick={() => { void remove(goal) }}
                      >
                        <span className="material-symbols-outlined text-[18px]" aria-hidden="true">delete_outline</span>
                        <span className="hidden sm:inline">{tr('지우기')}</span>
                      </button>
                    </li>
                  )
                })}
              </ul>
            )}
          </section>

          <section className={`${PANEL} shrink-0`} aria-labelledby="goal-new-title">
            <div className="flex items-center gap-3 px-4 pt-5 sm:px-5">
              <span className="grid size-10 shrink-0 place-items-center rounded-full bg-light-primary-soft text-light-primary dark:bg-dark-primary-soft dark:text-dark-primary" aria-hidden="true">
                <span className="material-symbols-outlined text-[22px]">add_task</span>
              </span>
              <h2 id="goal-new-title" className="m-0 font-title text-title-lg font-bold text-light-on-surface dark:text-dark-on-surface">
                {tr('새 목표')}
              </h2>
            </div>
            <div className="px-4 pb-5 sm:px-5">
              {full ? (
                <p className="m-0 mt-4 flex items-start gap-2 rounded-md bg-light-secondary-soft px-3 py-3 font-body text-body-sm text-light-on-secondary-soft dark:bg-dark-secondary-soft dark:text-dark-on-secondary-soft">
                  <span className="material-symbols-outlined shrink-0 text-[18px]" aria-hidden="true">info</span>
                  <span>{tr('목표는 {0}개까지 만들 수 있어요. 새로 만들려면 하나를 지워 주세요.', data.limit)}</span>
                </p>
              ) : (
                <form className="goal-new mt-4 flex flex-col gap-4" onSubmit={create} noValidate>
                  <label className="goal-field">
                    <span>{tr('목표 ({0}자 이하)', data.titleMax)}</span>
                    <input
                      ref={titleInput}
                      type="text"
                      value={title}
                      placeholder={tr('예: 토익 900점, 매일 30분 걷기')}
                      disabled={busy}
                      {...letterLimit(title, data.titleMax, setTitle)}
                    />
                  </label>
                  <div className="grid gap-3 sm:grid-cols-[minmax(0,1fr)_auto] sm:items-end">
                    <label className="goal-field">
                      <span>{tr('목표 날짜 (없어도 돼요)')}</span>
                      <input type="date" value={targetDate} disabled={busy} onChange={(event) => setTargetDate(event.target.value)} />
                    </label>
                    <button
                      type="submit"
                      className="inline-flex min-h-12 items-center justify-center gap-2 rounded-full bg-light-ink px-5 font-label text-label-lg font-semibold text-light-on-ink transition-colors hover:bg-light-ink-hover focus-visible:outline-light-primary disabled:cursor-default disabled:opacity-60 dark:bg-dark-ink dark:text-dark-on-ink dark:hover:bg-dark-ink-hover dark:focus-visible:outline-dark-primary"
                      disabled={busy}
                    >
                      <span className="material-symbols-outlined text-[18px]" aria-hidden="true">add</span>
                      {tr('목표 만들기')}
                    </button>
                  </div>
                </form>
              )}
            </div>
          </section>
        </>
      )}
    </div>
  )
}

export default GoalsPage
