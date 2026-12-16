import { colorOf } from './labelColors'
import type { Label } from './types'

type Props = {
  labels: Label[]
  selectedLabelId: number | null
  busy: boolean
  onPick: (labelId: number) => void
}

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
