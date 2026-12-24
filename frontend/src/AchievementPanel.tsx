import { useEffect, useId, useRef, useState } from 'react'
import { monthlyBadges } from './monthlyBadges'
import { tr } from './i18n'
import type { Achievement, Growth, MonthlyBadge } from './types'
import { DropPicture } from './ui/components/DropPicture'
import './AchievementPanel.css'

const MILESTONES: Record<Achievement['id'], [string, string]> = {
  FIRST_EVENT: ['event', '첫 일정 만들기'],
  TEAM: ['group', '팀에 가입하거나 팀 만들기'],
  STREAK: ['flag', '3일 연속 균형 달성'],
  WEEK: ['calendar_today', '월요일부터 일요일까지 5일 균형 달성'],
  HALF_MONTH: ['calendar_month', '한 달에 15일 균형 달성'],
}

export default function AchievementPanel({ growth, marketUnlocked }: { growth: Growth; marketUnlocked?: boolean }) {
  const { achievements } = growth
  const completed = achievements.filter(item => item.progress >= item.goal).length
  return (
    <section className="sprout-panel" aria-label={tr('업적')}>
      {growth.badges?.length ? <BadgeGrid key={growth.badgeMonth} badges={growth.badges} month={growth.badgeMonth} /> : null}
      <div className="sprout-layout">
        {marketUnlocked && <div className="sprout-achievements">
          <h3><DropPicture className="size-5" />{tr('이슬 모으기')}</h3>
          <ul>
            {[
              ['3일 연속 균형 달성', 15],
              ['월요일부터 일요일까지 5일 균형 달성', 40],
              ['한 달에 20일 균형 달성', 100],
              ['학생', 50],
              ['성인', 150],
            ].map(([name, amount]) => (
              <li key={name}><strong className="col-span-2">{tr(String(name))}</strong><span className="sprout-bonus">+{amount}</span></li>
            ))}
          </ul>
          <p>{tr('이슬로 이끼풀을 꾸며 보세요!')}</p>
        </div>}
        <div className="sprout-achievements">
          <h3>
            <span aria-hidden="true" className="material-symbols-outlined">verified</span>
            {tr('업적')} <small>{completed}/{achievements.length}</small>
          </h3>
          <ul>
            {achievements.map(({ id, progress, goal }) => {
              const [icon, name] = MILESTONES[id]
              const done = progress >= goal
              return (
                <li key={id} data-earned={done}>
                  <span className="material-symbols-outlined" aria-hidden="true">{done ? 'check_circle' : icon}</span>
                  <div>
                    <strong>{tr(name)}</strong>
                    <div className="sprout-progress">
                      {done ? tr('획득 완료') : goal === 1 ? tr('미달성') : <>
                        <progress aria-label={tr(name)} value={progress} max={goal} />
                        {tr('최고 {0}/{1}일', progress, goal)}
                      </>}
                    </div>
                  </div>
                </li>
              )
            })}
          </ul>
        </div>
      </div>
    </section>
  )
}

const tiers = { EASY: '쉬움', MEDIUM: '보통', HARD: '어려움' } as const

function BadgeGrid({ badges, month }: { badges: MonthlyBadge[]; month?: string }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const title = useId()
  const [selected, setSelected] = useState<MonthlyBadge['id']>()
  const available = badges.filter(b => Object.hasOwn(monthlyBadges, b.id))
  const active = available.find(b => b.id === selected)
  useEffect(() => {
    if (selected) dialog.current?.showModal()
  }, [selected])
  const earned = available.filter(b => b.progress >= b.goal)
  return (
    <div className="monthly-badges">
      <header>
        <span>{month}</span>
        <h3>{tr('이달의 배지')} <small>{earned.length} / {available.length}</small></h3>
        <p>{tr('매월 1일 한국 시간 0시에 초기화돼요. 받은 이슬은 그대로 남아요.')}</p>
      </header>
      {Object.entries(tiers).map(([tier, label]) => (
        <section key={tier} data-tier={tier}>
          <h4>{tr(label)}</h4>
          <div className="badge-grid">
            {available.filter(b => b.tier === tier).map(b => {
              const [picture, name] = monthlyBadges[b.id]
              const done = b.progress >= b.goal
              return (
                <button type="button" key={b.id} data-earned={done} aria-haspopup="dialog"
                  onClick={() => setSelected(b.id)}>
                  <span className="badge-art" aria-hidden="true">
                    <span>{picture}</span>
                    <i className="material-symbols-outlined">{done ? 'check' : 'lock'}</i>
                  </span>
                  <strong>{tr(name)}</strong>
                  <small>{done ? tr('획득 완료') : b.progress + ' / ' + b.goal}</small>
                </button>
              )
            })}
          </div>
        </section>
      ))}
      <dialog ref={dialog} className="badge-detail" aria-labelledby={title} data-tier={active?.tier}
        onClose={event => { event.stopPropagation(); setSelected(undefined) }}
        onClick={event => { if (event.target === event.currentTarget) event.currentTarget.close() }}>
        {active && <div>
          <span className="badge-art" aria-hidden="true">{monthlyBadges[active.id][0]}</span>
          <small>{tr(tiers[active.tier])} · {active.progress} / {active.goal}</small>
          <h3 id={title}>{tr(monthlyBadges[active.id][1])}</h3>
          <p>{tr(monthlyBadges[active.id][2], active.goal)}</p>
          <small>{tr('라벨이 있는 일정의 첫 완료만 집계해요. 균형은 한국 시간 자정에 목표의 75~125%로 확정돼요.')}</small>
          <strong><DropPicture className="size-6" />+{tr('{0} 이슬', active.reward)}</strong>
          <small>{tr(active.progress >= active.goal ? '지갑에 지급 완료' : '달성하면 자동 지급')}</small>
          <button type="button" className="btn-primary" onClick={() => dialog.current?.close()}>{tr('닫기')}</button>
        </div>}
      </dialog>
    </div>
  )
}
