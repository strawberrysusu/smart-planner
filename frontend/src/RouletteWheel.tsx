import type { RecommendItem } from './types'
import { tr, trPreset } from './i18n'

function sliceColor(index: number, count: number) {
  const color = index % 10
  return `var(--slice-${index === count - 1 && color === 0 ? 1 : color})`
}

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
  const dense = count > 10
  const rayLines = count <= 20 ? 2 : 1
  const rayFont = count <= 14 ? 3.3 : count <= 20 ? 2.85 : count <= 24 ? 2.95 : 2.65
  const rayStart = Math.max(16, Math.ceil(count * (1.15 * rayFont * rayLines + 0.8) / (2 * Math.PI)))
  const path = sector(step)
  // 당첨 칸을 마지막에 그려야 옆 칸의 구분선이 초록 테두리 한쪽을 덮지 않는다.
  const slices = items.map((item, index) => ({ item, index }))
  const winnerSlot = slices.findIndex(({ item }) => item.id === winner)
  if (winnerSlot >= 0 && winnerSlot < slices.length - 1) {
    slices.push(...slices.splice(winnerSlot, 1))
  }
  return (
    <div className={`rw-wheel${spinning ? ' rw-spinning' : ''}`}>
      <div className="rw-frame" aria-hidden="true">
        <div className="rw-disc" style={{ transform: `rotate(${angle}deg)` }}
          onTransitionEnd={event => {
            if (spinning && event.target === event.currentTarget && event.propertyName === 'transform') onStop()
          }}>
          <svg viewBox="0 0 400 400" className="rw-pie">
            {count === 1 && <circle cx="200" cy="200" r="200" fill="var(--slice-0)" stroke="var(--divider)" />}
            {count > 1 && slices.map(({ item, index }) => (
              <path key={item.id} d={path} transform={`rotate(${step * index} 200 200)`}
                fill={sliceColor(index, count)} stroke="var(--divider)" strokeWidth={count > 18 ? 1.3 : 2.4}
                className={winner === item.id ? 'rw-winning-slice' : ''} />
            ))}
            {count > 0 && <circle className="rw-marker" cx="200" cy="16" r="7" fill="var(--pin)" stroke="white" strokeWidth="2" />}
          </svg>
        </div>
        {items.map((item, index) => {
          const a = (angle + index * step) % 360
          const radians = a * Math.PI / 180
          const flip = dense && a > 180
          const style = dense ? {
            // 왼쪽 반원에서는 글자를 뒤집어 읽기 방향을 유지한다.
            left: flip ? 'auto' : '50%',
            right: flip ? '50%' : 'auto',
            transform: `rotate(${a + (flip ? 90 : -90)}deg)`,
            transformOrigin: flip ? 'right center' : 'left center',
            textAlign: flip ? 'right' as const : 'left' as const,
            paddingLeft: flip ? '1.5cqw' : `${rayStart}cqw`,
            paddingRight: flip ? `${rayStart}cqw` : '1.5cqw',
            fontSize: `${rayFont}cqw`,
            marginTop: `${-(rayFont * 1.15 * rayLines) / 2}cqw`,
          } : {
            left: `${50 + 35 * Math.sin(radians)}%`, top: `${50 - 35 * Math.cos(radians)}%`,
            transform: 'translate(-50%, -50%)',
          }
          const className = dense
            ? `rw-ray${rayLines > 1 ? ' rw-ray-wrap' : ''}${flip ? ' rw-ray-flip' : ''}`
            : `rw-caption${count > 10 ? ' rw-compact' : ''}`
          return (
            <div key={item.id} className={className} style={style}>
              <span className="rw-label" dir="auto">{trPreset(item.title)}</span>
            </div>
          )
        })}
      </div>
      <svg className="rw-pin" viewBox="0 0 48 58" aria-hidden="true">
        <path d="M5 24a20 20 0 1 1 38 0L28 53q-4 6-8 0Z" fill="var(--pin)" stroke="#fff" strokeWidth="3" />
        <path d="M11 19q1-9 11-11" fill="none" stroke="white" strokeOpacity="0.55" strokeWidth="3" strokeLinecap="round" />
        <circle cx="24" cy="21" r="6.5" fill="white" />
      </svg>
      <button type="button" className="rw-spin" aria-label={tr('룰렛 돌리기')} disabled={locked || !count} onClick={onSpin}>
        {spinning ? tr('선택 중') : winner === null ? tr('돌리기') : tr('한 번 더')}
      </button>
    </div>
  )
}
