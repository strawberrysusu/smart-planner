import { useEffect, useEffectEvent } from 'react'

// 창 안의 버튼을 누른 뒤 그 버튼이 사라지면 초점이 본문으로 나가, 창에 건 키 처리가 Esc를 받지 못한다.
export function useEscapeOutside(onClose: () => void) {
  const handle = useEffectEvent((event: KeyboardEvent) => {
    if (event.key !== 'Escape' || event.isComposing || event.defaultPrevented) return
    if (document.activeElement === null || document.activeElement === document.body) onClose()
  })
  useEffect(() => {
    const listen = (event: KeyboardEvent) => handle(event)
    window.addEventListener('keydown', listen)
    return () => window.removeEventListener('keydown', listen)
  }, [])
}
