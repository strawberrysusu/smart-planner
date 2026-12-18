import { zoneFor, type Range } from './garden'
import './garden.css'

export function BalanceMeter({
  range,
  limit,
  load,
  small = false,
}: {
  range: Range
  limit: number
  load: number
  small?: boolean
}) {
  const zone = zoneFor(range, load)
  return (
    <span className={small ? 'kg-meter kg-small' : 'kg-meter'} aria-hidden="true" data-zone={zone}>
      <span
        style={{ left: (range.low / limit) * 100 + '%', width: ((range.high - range.low) / limit) * 100 + '%' }}
      />
      <i style={{ left: Math.max(0, Math.min(100, (load / limit) * 100)) + '%' }}>
        {zone === 'over' && !small && (
          <svg viewBox="0 0 20 20">
            <path
              d="M6 7v1m8-1v1M5 12Q10 18 15 12"
              stroke="#583f23"
              strokeWidth="2"
              strokeLinecap="round"
              fill="none"
            />
          </svg>
        )}
      </i>
    </span>
  )
}
