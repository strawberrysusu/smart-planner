import type { TouchEvent } from 'react'

type SwipeStart = {
  x: number
  y: number
  time: number
  atLeft: boolean
  atRight: boolean
}

export function createCalendarSwipe() {
  let start: SwipeStart | null = null
  return (move: (direction: -1 | 1) => void) => {
    function cancel() {
      start = null
    }

    return {
      onTouchStartCapture(e: TouchEvent<HTMLDivElement>) {
        cancel()
        if (e.touches.length !== 1 || !(e.target instanceof window.Element) || !e.currentTarget.contains(e.target)) return
        if (e.target.closest('input, textarea, select, [contenteditable], [role="menu"], dialog')) return
        const { clientX: x, clientY: y } = e.touches[0]
        if (x < 20 || x > window.innerWidth - 20) return
        // 주간 표 안에서 시작한 가로 스크롤은 끝에 도달해도 같은 주에 머문다.
        const grid = e.target.closest('[data-time-grid]')
        start = {
          x, y, time: e.timeStamp,
          atLeft: !grid || grid.scrollLeft <= 1,
          atRight: !grid || grid.scrollLeft + grid.clientWidth >= grid.scrollWidth - 1,
        }
      },
      onTouchMoveCapture(e: TouchEvent<HTMLDivElement>) {
        const origin = start
        if (!origin) return
        const touch = e.touches[0]
        if (e.touches.length !== 1 || Math.abs(touch.clientY - origin.y) > Math.max(12, Math.abs(touch.clientX - origin.x))) cancel()
      },
      onTouchCancelCapture: cancel,
      onTouchEndCapture(e: TouchEvent<HTMLDivElement>) {
        const origin = start
        cancel()
        if (!origin || e.touches.length || e.timeStamp - origin.time >= 500) return
        const touch = e.changedTouches[0]
        const dx = touch.clientX - origin.x
        if (Math.abs(dx) < Math.max(56, 2 * Math.abs(touch.clientY - origin.y))) return
        if (dx < 0 ? origin.atRight : origin.atLeft) move(dx < 0 ? 1 : -1)
      },
    }
  }
}
