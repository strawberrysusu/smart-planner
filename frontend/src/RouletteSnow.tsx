import { tr } from './i18n'

function Snowflake() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round">
      {[0, 60, 120].map(angle => <path key={angle} transform={`rotate(${angle} 12 12)`} d="M12 1v22M9 3l3 3 3-3M9 21l3-3 3 3" />)}
    </svg>
  )
}

const snowflakes = Array.from({ length: 32 }, (_, i) => (
  <i key={i} style={{ left: (i * 37 % 97 + 1) + '%', animationDuration: (10 + i * 7 % 9) + 's',
    animationDelay: -(i * 0.618 % 1) * (10 + i * 7 % 9) + 's' }}>
    {i % 4 === 0 && <Snowflake />}
  </i>
))

export function RouletteSnow({ show }: { show: boolean }) {
  if (!show) return null
  return <div className="rw-snow" aria-hidden="true">{snowflakes}</div>
}

export function RouletteSnowToggle({ snow, onToggle }: { snow: boolean; onToggle: () => void }) {
  return (
    <button type="button" role="switch" className="rw-snow-toggle" aria-label={tr('눈 효과')} aria-checked={snow}
      title={snow ? tr('눈 효과 끄기') : tr('눈 효과 켜기')} onClick={onToggle}>
      <Snowflake />
    </button>
  )
}
