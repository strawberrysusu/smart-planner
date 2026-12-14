import type { RecommendItem } from './types'
import FoodArt from './FoodArt'

const colors = ['#ffe4a4', '#a7e4ff', '#c5edcc', '#ffc8b4', '#d5ccff', '#ffda93', '#afe9e5', '#ffc7d7', '#bed8ff', '#d7efad']

function sector(step: number) {
  const half = step * Math.PI / 360
  const x = 200 * Math.sin(half)
  const y = 200 - 200 * Math.cos(half)
  return `M200 200 L${200 - x} ${y} A200 200 0 0 1 ${200 + x} ${y} Z`
}

type WheelProps = {
  items: RecommendItem[]
  angle: number
  winner: number | null
  spinning: boolean
  locked: boolean
  onSpin: () => void
  onStop: () => void
}

export default function RouletteWheel({ items, angle, winner, spinning, locked, onSpin, onStop }: WheelProps) {
  const count = items.length
  const step = 360 / Math.max(count, 1)
  const dense = count > 12
  const path = sector(step)
  return (
    <div className={`rw-wheel${spinning ? ' rw-spinning' : ''}`}>
      <svg className="rw-lights" viewBox="0 0 400 400" aria-hidden="true">
        {Array.from({ length: 40 }, (_, i) => <circle key={i} transform={`rotate(${i * 9} 200 200)`} cx="200" cy="10" r="2.5" />)}
      </svg>
      <div className="rw-frame" aria-hidden="true">
        <div className="rw-disc" style={{ transform: `rotate(${angle}deg)` }}
          onTransitionEnd={event => {
            if (spinning && event.target === event.currentTarget && event.propertyName === 'transform') onStop()
          }}>
          <svg viewBox="0 0 400 400" className="rw-pie">
            {count === 1 && <circle cx="200" cy="200" r="200" fill={colors[0]} />}
            {count > 1 && items.map((item, index) => (
              <path key={item.id} d={path} transform={`rotate(${step * index} 200 200)`}
                fill={index === count - 1 && index % colors.length === 0 ? '#c3c5ff' : colors[index % colors.length]} stroke="#fff" strokeWidth={count > 18 ? 1.3 : 2.4}
                className={winner === item.id ? 'rw-winning-slice' : ''} />
            ))}
          </svg>
          {items.map((item, index) => {
            const a = index * step
            const radians = a * Math.PI / 180
            const style = dense ? { transform: `rotate(${a - 90}deg)` } : {
              left: `${50 + 35 * Math.sin(radians)}%`, top: `${50 - 35 * Math.cos(radians)}%`,
              transform: `translate(-50%, -50%) rotate(${-angle}deg)`,
            }
            return (
              <div key={item.id} className={dense ? 'rw-ray' : `rw-caption${count > 10 ? ' rw-compact' : ''}`} style={style}>
                {!dense && <span className="rw-food"><FoodArt title={item.title} /></span>}
                <span className="rw-label" dir="auto">{item.title}</span>
              </div>
            )
          })}
        </div>
      </div>
      <svg className="rw-pin" viewBox="0 0 48 58" aria-hidden="true">
        <path d="M5 24a20 20 0 1 1 38 0L28 53q-4 6-8 0Z" fill="#ff603d" stroke="#fff" strokeWidth="3" />
        <path d="M11 19q1-9 11-11" fill="none" stroke="#ffa280" strokeWidth="3" strokeLinecap="round" />
        <circle cx="24" cy="21" r="6.5" fill="#fff9ec" />
      </svg>
      <button type="button" className="rw-spin" aria-label="룰렛 돌리기" disabled={locked || !count} onClick={onSpin}>
        <svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="2.6" strokeLinecap="round" strokeLinejoin="round">
          <path d="M20 10a8.3 8.3 0 1 0-.9 6M20 4v6h-6" />
        </svg>
        {spinning ? '선택 중' : winner === null ? '돌리기' : '한 번 더'}
      </button>
    </div>
  )
}
