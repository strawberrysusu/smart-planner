// 이번 달에 모은 보상 스푼과 주간·월간 한도를 보여 주는 칸이에요.
// 같은 화면의 '예상 부담' 스푼과 헷갈리지 않게 이름을 '보상 스푼'으로 적어요.
import { tr } from './i18n'
import type { SpoonStatus } from './types'

function SpoonStatusBar({ status }: { status: SpoonStatus }) {
  const limits = [
    { name: tr('이번 주'), earned: status.earnedThisWeek, limit: status.weeklyLimit },
    { name: tr('이번 달'), earned: status.earnedThisMonth, limit: status.monthlyLimit },
  ]
  return (
    <section
      aria-label={tr('보상 스푼 현황')}
      className="p-3 rounded-md bg-light-surface-container-lowest dark:bg-dark-surface-container border border-light-outline-variant dark:border-dark-outline-variant flex flex-col gap-2 shrink-0"
    >
      <div className="flex items-baseline justify-between gap-2">
        <span className="font-title text-title-sm">{tr('보상 스푼')}</span>
        <span className="font-mono text-mono-md tabular-nums">{tr('{0}개##개수', status.balance)}</span>
      </div>
      {limits.map(({ name, earned, limit }) => (
        <div key={name} className="flex items-center gap-2 font-label text-label-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
          <span className="shrink-0">{name}</span>
          <div className="flex-1 h-1.5 rounded-full bg-light-surface-container-high dark:bg-dark-surface-container-high overflow-hidden" aria-hidden="true">
            <div
              className="h-full rounded-full bg-light-tertiary dark:bg-dark-tertiary"
              style={{ width: `${Math.min(100, (earned / limit) * 100)}%` }}
            />
          </div>
          <span className="font-mono tabular-nums shrink-0">
            {earned}/{limit}
          </span>
        </div>
      ))}
    </section>
  )
}

export default SpoonStatusBar
