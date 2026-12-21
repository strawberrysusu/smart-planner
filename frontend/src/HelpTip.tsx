import { useEffect, useId, useRef, useState, type ReactNode } from 'react'
import './HelpTip.css'

type Props = {
  label: string
  below?: boolean
  children: ReactNode
}

export default function HelpTip({ label, below, children }: Props) {
  const [open, setOpen] = useState(false)
  const box = useRef<HTMLSpanElement>(null)
  const id = useId()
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
