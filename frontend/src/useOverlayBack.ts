import { useEffect, useRef } from 'react'

export type OverlayHistory = { open: (cancel: () => void) => boolean; close: () => void }

// 휴대폰에서 뒤로 가기를 누르면 화면을 떠나지 않고 열린 창부터 닫는다.
export function useOverlayBack(history: OverlayHistory | undefined, hide: () => void) {
  const active = useRef<OverlayHistory | null>(null)
  useEffect(() => () => active.current?.close(), [])
  return {
    opened() {
      if (history?.open(() => {
        active.current = null
        hide()
      })) active.current = history
    },
    close() {
      if (active.current) active.current.close()
      else hide()
    },
  }
}
