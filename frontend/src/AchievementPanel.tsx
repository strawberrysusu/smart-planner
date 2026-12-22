import { tr } from './i18n'
import type { Achievement, Growth } from './types'
import { SproutPicture } from './ui/components/GrowthPictures'
import './AchievementPanel.css'

const MILESTONES: Record<Achievement['id'], [string, string]> = {
  FIRST_EVENT: ['event', '첫 일정 만들기'],
  TEAM: ['group', '팀에 가입하거나 팀 만들기'],
  STREAK: ['flag', '3일 연속 균형 달성'],
  WEEK: ['calendar_today', '월요일부터 일요일까지 5일 균형 달성'],
  HALF_MONTH: ['calendar_month', '한 달에 15일 균형 달성'],
}

export default function AchievementPanel({ growth }: { growth: Growth }) {
  const { achievements, activity, target, projectedSprouts } = growth
  const completed = achievements.filter(item => item.progress >= item.goal).length
  const low = Math.ceil(target * 85 / 100)
  const high = Math.floor(target * 115 / 100)
  return (
    <section className="sprout-panel" aria-label={tr('새싹 획득 방법')}>
      <div className="sprout-layout">
        <div className="sprout-daily">
          <h3><SproutPicture />{tr('매일 받는 새싹')}</h3>
          <p>{tr('라벨이 있는 일정을 처음 완료하면 라벨 점수가 오늘 활동에 더해져요. 한국 시간 자정에 균형에 따라 새싹을 받아요.')}</p>
          <p>{tr('균형은 목표의 85~115%예요. 새싹은 이끼풀을 키워요.')}</p>
          <div className="sprout-today">
            <strong>{tr('오늘 활동 {0}/{1}점', activity, target)}</strong>
            <span>{tr('자정에 새싹 +{0} 예상', projectedSprouts)}</span>
          </div>
          <p>{low === high ? tr('오늘은 {0}점이 가장 좋아요.', low) : tr('오늘은 {0}~{1}점이 가장 좋아요.', low, high)}</p>
          <table>
            <thead><tr><th>{tr('목표와의 차이')}</th><th>{tr('새싹')}</th></tr></thead>
            <tbody>
              {[[tr('15% 이하'), 100], ['>15–35%', 70], ['>35–60%', 40], [tr('60% 초과'), 10]].map(([range, amount]) => (
                <tr key={amount} aria-current={amount === projectedSprouts ? 'true' : undefined}>
                  <td>{range}</td><td>+{amount}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <p>{tr('일일 누적 새싹 {0}개', growth.dailySprouts)}</p>
        </div>
        <div className="sprout-achievements">
          <h3>
            <span aria-hidden="true" className="material-symbols-outlined">verified</span>
            {tr('업적')} <small>{completed}/{achievements.length}</small>
          </h3>
          <p>{tr('각 업적의 보너스는 처음 달성할 때 한 번만 자동으로 받아요. 일일 한도와 별개예요.')}</p>
          <ul>
            {achievements.map(({ id, progress, goal, reward }) => {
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
                  <span className="sprout-bonus"><SproutPicture className="size-4" />+{reward}</span>
                </li>
              )
            })}
          </ul>
          <p>{tr('업적 누적 새싹 {0}개', growth.achievementSprouts)}</p>
        </div>
      </div>
    </section>
  )
}
