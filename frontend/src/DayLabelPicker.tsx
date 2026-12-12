// 이 파일 한눈에 보기: DayLabelPicker.tsx
// 기존 개인 달력 CalendarPage 에서 선택한 날짜에 라벨을 붙이고 떼는 버튼 모음이에요.
// 예를 들어 "공부"를 처음 누르면 그날에 붙고 한 번 더 누르면 떼어져요. 한 일정의 색과 날짜 전체의 라벨은 별개예요.
// 현재 주 화면에서 같은 동작을 찾으려면 PlannerApp.tsx 의 /api/day-labels 요청을 찾아보세요.

// 색 이름을 실제 바탕색과 글자색으로 바꾸는 함수, 라벨의 자료 모양을 가져와요.
import { colorOf } from './labelColors'
import type { Label } from './types'

// Props 는 바깥 화면이 넘겨주는 값들이에요. Label[] 은 라벨 여러 개, number | null 은 숫자 또는 값 없음이에요.
type Props = {
  labels: Label[] // 내 라벨들 (설정에서 정한 순서)
  selectedLabelId: number | null // 고른 날짜에 지금 붙어 있는 라벨 (없으면 null)
  busy: boolean // 저장하는 동안 true. 누르지 못하게 한다
  // onPick 은 누른 라벨의 번호를 받을 함수예요. void 는 돌려받을 값이 필요 없다는 뜻이에요.
  onPick: (labelId: number) => void
}

// React 가 함수의 결과를 화면에 그려요. <>와 </>는 설명과 버튼 묶음을 하나로 감싼 표시예요.
// 고른 날짜에 붙일 라벨 고르기. 누르면 붙고, 이미 붙은 라벨을 다시 누르면 떼어진다
function DayLabelPicker({ labels, selectedLabelId, busy, onPick }: Props) {
  // 아래 map 은 라벨 한 개마다 버튼 하나를 만들어요. onClick 은 클릭할 때만 onPick 을 불러요.
  // 이미 붙어 있는지는 바깥 CalendarPage 가 보고 저장 또는 해제를 결정해요.
  return (
    <>
      <p className="sub small">라벨을 누르면 붙고, 한 번 더 누르면 떼어져요.</p>
      <div className="chips">
        {labels.map((label) => {
          // color.bg 는 바탕, color.fg 는 글자색이에요. 똑같은 번호일 때만 on 이 true 가 돼요.
          const color = colorOf(label.color)
          const on = selectedLabelId === label.id
          // key 로 각 버튼을 구분해요. 고른 라벨은 테두리를 보이고 aria-pressed 로 화면 읽기 도구에도 선택을 알려요.
          // busy 가 true 인 동안은 disabled 로 또 누르지 못하게 해요.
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
