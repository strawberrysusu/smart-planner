import { tr } from './i18n'
import type { Achievement, Growth } from './types'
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
