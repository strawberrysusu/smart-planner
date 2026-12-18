// 마우스를 올리거나 누르면 설명 상자가 나오는 작은 ? 버튼이에요. 이끼풀 화면의 성장 단계와 상점의 스푼 설명이 함께 써요.
import { useEffect, useId, useRef, useState, type ReactNode } from 'react'
import './HelpTip.css'

type Props = {
  label: string // 화면 읽기 도구가 읽을 버튼 이름
  below?: boolean // 화면 위쪽에 있어서 설명을 버튼 아래로 펼칠 때
  children: ReactNode
}

export default function HelpTip({ label, below, children }: Props) {
  const [open, setOpen] = useState(false)
  const box = useRef<HTMLSpanElement>(null)
  const id = useId()
  // 바깥을 누르거나 Esc를 누르면 닫혀요
  useEffect(() => {
    if (!open) return
    const onPointer = (event: PointerEvent) => { if (!box.current?.contains(event.target as Node)) setOpen(false) }
    const onKey = (event: KeyboardEvent) => { if (event.key === 'Escape') setOpen(false) }
    document.addEventListener('pointerdown', onPointer)
    document.addEventListener('keydown', onKey)
    return () => {
      document.removeEventListener('pointerdown', onPointer)
      document.removeEventListener('keydown', onKey)
    }
  }, [open])
  return (
    <span className="help-tip" ref={box} data-open={open ? '' : undefined} data-below={below ? '' : undefined}>
      <button type="button" aria-label={label} aria-expanded={open} aria-controls={id} onClick={() => setOpen(!open)}>?</button>
      <span id={id} className="help-tip-box" role="note">{children}</span>
    </span>
  )
}
