import { useId, useLayoutEffect, useRef, useState, type KeyboardEvent } from 'react'
import { createPortal } from 'react-dom'
import './EventQuickMenu.css'
import { tr } from '../../i18n'

export type QuickAction = 'delete' | 'edit' | 'share' | 'duplicate' | 'copyText'

type Props = {
  title: string
  x: number
  y: number
  onAction: (action: QuickAction) => void
  onClose: () => void
}

const items = [
  { action: 'delete', label: '삭제', icon: 'delete', description: '휴지통으로 이동' },
  { action: 'edit', label: '편집', icon: 'edit', description: '일정 정보 수정' },
  { action: 'share', label: '공유', icon: 'share', description: '보낼 내용 확인' },
  { action: 'duplicate', label: '복사', icon: 'content_copy', description: '같은 내용으로 새 일정 작성' },
  { action: 'copyText', label: '텍스트 복사', icon: 'content_paste', description: '제목과 날짜·시간만 복사' },
] as const

// 누른 지점 아래에 자리가 없으면 위로 열고, 양쪽 다 좁으면 메뉴 안에서 스크롤해요.
function placeMenu(menu: HTMLDivElement, x: number, y: number) {
  const viewport = window.visualViewport
  const width = viewport?.width ?? window.innerWidth
  const height = viewport?.height ?? window.innerHeight
  const gap = 10
  const left = (viewport?.offsetLeft ?? 0) + gap
  const top = (viewport?.offsetTop ?? 0) + gap
  const availableWidth = Math.max(0, width - gap * 2)
  const availableHeight = Math.max(0, height - gap * 2)
  menu.style.maxWidth = `${availableWidth}px`
  menu.style.maxHeight = `${availableHeight}px`
  const rect = menu.getBoundingClientRect()
  const lastX = left + availableWidth - rect.width
  const lastY = top + availableHeight - rect.height
  const above = y - gap - rect.height
  const startY = y + gap > lastY && above >= top ? above : y + gap
  menu.style.left = `${Math.max(left, Math.min(x, lastX))}px`
  menu.style.top = `${Math.max(top, Math.min(startY, lastY))}px`
}

export function EventQuickMenu({ title, x, y, onAction, onClose }: Props) {
  const menuRef = useRef<HTMLDivElement>(null)
  const pressed = useRef<Element | null>(null)
  const [focused, setFocused] = useState(0)
  const id = useId()

  useLayoutEffect(() => {
    const menu = menuRef.current!
    const place = () => placeMenu(menu, x, y)
    place()
    const viewport = window.visualViewport
    window.addEventListener('resize', place)
    viewport?.addEventListener('resize', place)
    viewport?.addEventListener('scroll', place)
    return () => {
      window.removeEventListener('resize', place)
      viewport?.removeEventListener('resize', place)
      viewport?.removeEventListener('scroll', place)
    }
  }, [x, y])

  useLayoutEffect(() => {
    menuRef.current?.querySelector<HTMLButtonElement>('[role="menuitem"]')?.focus({ preventScroll: true })
  }, [])

  function navigate(event: KeyboardEvent<HTMLDivElement>) {
    event.stopPropagation()
    const buttons = event.currentTarget.querySelectorAll<HTMLButtonElement>('[role="menuitem"]')
    let next: number
    switch (event.key) {
      case 'Escape':
      case 'Tab':
        event.preventDefault()
        onClose()
        return
      case 'ArrowDown': next = (focused + 1) % buttons.length; break
      case 'ArrowUp': next = (focused - 1 + buttons.length) % buttons.length; break
      case 'Home': next = 0; break
      case 'End': next = buttons.length - 1; break
      default: return // Enter와 Space는 버튼 고유의 클릭 동작을 사용해요.
    }
    event.preventDefault()
    buttons[next].focus()
  }

  function pressTarget(target: EventTarget) {
    const element = target as Element
    return element.closest('[role="menuitem"]') ?? element
  }

  return createPortal(
    <div
      className="event-quick-layer"
      onContextMenu={event => { event.preventDefault(); event.stopPropagation() }}
      onPointerDown={event => { event.stopPropagation(); pressed.current = pressTarget(event.target) }}
      onTouchStart={event => {
        // 포인터 이벤트가 없는 터치 환경에서도 메뉴 안에서 새로 누른 경우만 받아요.
        pressed.current = event.touches.length === 1 ? pressTarget(event.target) : null
      }}
      onTouchCancel={() => { pressed.current = null }}
      onMouseDown={event => {
        if (!(event.target as Element).closest('button')) event.preventDefault()
      }}
      onPointerCancel={() => { pressed.current = null }}
      onClickCapture={event => {
        // 길게 누른 손을 뗄 때 발생하는 클릭은 메뉴에서 시작한 누름이 아니에요.
        // 키보드·보조기기의 클릭은 포인터 없이도 바로 실행해요.
        const start = pressed.current
        pressed.current = null
        const pointerClick = event.detail > 0 || (event.nativeEvent as PointerEvent).pointerType
        if (pointerClick && start !== pressTarget(event.target)) {
          event.preventDefault()
          event.stopPropagation()
        }
      }}
      onClick={event => {
        event.stopPropagation()
        if (event.target === event.currentTarget) onClose()
      }}
    >
      <div ref={menuRef} role="menu" aria-label={tr('{0} 일정 메뉴', title)} className="event-quick-menu" onKeyDown={navigate}>
        <div className="event-quick-title" aria-hidden="true">{title}</div>
        {items.map(({ action, label, icon, description }, index) => (
          <button
            type="button" role="menuitem" key={action}
            aria-label={tr(label)} aria-describedby={`${id}-${action}`}
            className={`event-quick-item${action === 'delete' ? ' event-quick-delete' : ''}`}
            tabIndex={focused === index ? 0 : -1}
            onFocus={() => setFocused(index)}
            onClick={() => onAction(action)}
          >
            <span className="material-symbols-outlined" aria-hidden="true">{icon}</span>
            <span>{tr(label)}<small id={`${id}-${action}`}>{tr(description)}</small></span>
          </button>
        ))}
      </div>
    </div>,
    document.body,
  )
}
