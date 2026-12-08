import { colorOf } from './labelColors'
import type { Label } from './types'

type Props = {
  labels: Label[] // 내 라벨들 (설정에서 정한 순서)
  selectedLabelId: number | null // 고른 날짜에 지금 붙어 있는 라벨 (없으면 null)
  busy: boolean // 저장하는 동안 true. 누르지 못하게 한다
  onPick: (labelId: number) => void
}

// 고른 날짜에 붙일 라벨 고르기. 누르면 붙고, 이미 붙은 라벨을 다시 누르면 떼어진다
function DayLabelPicker({ labels, selectedLabelId, busy, onPick }: Props) {
  return (
    <>
      <p className="sub small">라벨을 누르면 붙고, 한 번 더 누르면 떼어져요.</p>
      <div className="chips">
        {labels.map((label) => {
          const color = colorOf(label.color)
          const on = selectedLabelId === label.id
          return (
            <button
              key={label.id}
              type="button"
              className="chip"
              aria-pressed={on}
              disabled={busy}
              onClick={() => onPick(label.id)}
              style={{ background: color.bg, color: color.fg, borderColor: on ? color.fg : 'transparent' }}
            >
              {label.name}
            </button>
          )
        })}
      </div>
    </>
  )
}

export default DayLabelPicker
