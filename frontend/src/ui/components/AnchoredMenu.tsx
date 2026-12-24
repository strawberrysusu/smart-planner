import { createContext, useContext, useEffect, useLayoutEffect, useRef, useState, type ComponentProps, type KeyboardEvent, type ReactNode } from 'react'
import { createPortal } from 'react-dom'

type Props = {
  label: string
  button: ReactNode
  buttonLabel?: string
  buttonClass: string
  disabled?: boolean
  busy?: boolean
  align?: 'left' | 'right'
  children: ReactNode
}

const ITEM = 'flex w-full min-h-10 items-center gap-2.5 px-3 py-1.5 text-left font-body text-body-md text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-highest focus-visible:outline-2 focus-visible:-outline-offset-2'

const CloseMenu = createContext(() => {})

// 여러 개를 고르는 menuitemcheckbox만 눌러도 메뉴를 닫지 않는다.
// 닫기와 동작을 한 처리기에서 해야 한다. 닫기를 먼저 따로 처리하면 누른 항목이 사라져 동작하지 않는다.
export function MenuItem({ role = 'menuitem', onClick, ...props }: Omit<ComponentProps<'button'>, 'role' | 'onClick'> & {
  role?: 'menuitem' | 'menuitemradio' | 'menuitemcheckbox'
  onClick: () => void
}) {
  const close = useContext(CloseMenu)
  return <button type="button" role={role} tabIndex={-1} className={ITEM} {...props} onClick={() => {
    if (role !== 'menuitemcheckbox') close()
    onClick()
  }} />
}

// 누른 단추 바로 아래에 펼치는 메뉴. 항목은 MenuItem으로 넣는다.
export function AnchoredMenu({ label, button, buttonLabel, buttonClass, disabled, busy, align = 'left', children }: Props) {
  const [open, setOpen] = useState(false)
  const trigger = useRef<HTMLButtonElement>(null)
  const menu = useRef<HTMLDivElement>(null)

  useLayoutEffect(() => {
    if (!open) return
    const box = menu.current!
    const place = () => {
      const rect = trigger.current!.getBoundingClientRect()
      const left = align === 'right' ? rect.right - box.offsetWidth : rect.left
      box.style.left = Math.max(8, Math.min(left, window.innerWidth - box.offsetWidth - 8)) + 'px'
      box.style.top = Math.max(8, Math.min(rect.bottom + 4, window.innerHeight - box.offsetHeight - 8)) + 'px'
    }
    place()
    const items = box.querySelectorAll<HTMLElement>('[role^="menuitem"]')
    ;([...items].find(item => item.getAttribute('aria-checked') === 'true') ?? items[0])?.focus({ preventScroll: true })
    window.addEventListener('resize', place)
    window.addEventListener('scroll', place, true)
    return () => {
      window.removeEventListener('resize', place)
      window.removeEventListener('scroll', place, true)
    }
  }, [open, align])

  useEffect(() => {
    if (!open) return
    const outside = (event: Event) => {
      const target = event.target as Node
      if (!menu.current?.contains(target) && !trigger.current?.contains(target)) setOpen(false)
    }
    document.addEventListener('pointerdown', outside)
    document.addEventListener('focusin', outside)
    return () => {
      document.removeEventListener('pointerdown', outside)
      document.removeEventListener('focusin', outside)
    }
  }, [open])

  function close() {
    setOpen(false)
    trigger.current?.focus({ preventScroll: true })
  }

  function handleKey(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key === 'Escape' || event.key === 'Tab') {
      // Tab은 단추에서 이어지게 하고, Esc는 뒤의 화면까지 닫지 않게 한다.
      if (event.key === 'Escape') event.preventDefault()
      event.stopPropagation()
      close()
      return
    }
    const items = [...event.currentTarget.querySelectorAll<HTMLElement>('[role^="menuitem"]')]
    const at = items.indexOf(document.activeElement as HTMLElement)
    const next = event.key === 'ArrowDown' ? (at + 1) % items.length
      : event.key === 'ArrowUp' ? (at <= 0 ? items.length : at) - 1
      : event.key === 'Home' ? 0
      : event.key === 'End' ? items.length - 1
      : null
    if (next === null) return
    event.preventDefault()
    event.stopPropagation()
    items[next]?.focus()
  }

  return <>
    <button ref={trigger} type="button" aria-haspopup="menu" aria-expanded={open} aria-label={buttonLabel} aria-busy={busy || undefined}
      disabled={disabled} className={buttonClass} onClick={() => setOpen(!open)}
      onKeyDown={event => {
        if (event.key === 'ArrowDown' && !open) { event.preventDefault(); setOpen(true) }
      }}>
      {button}
    </button>
    {open && createPortal(
      <div ref={menu} role="menu" aria-label={label} onKeyDown={handleKey}
        className="fixed z-[70] w-max min-w-56 max-w-[min(20rem,calc(100vw-16px))] max-h-[min(34rem,calc(100dvh-16px))] overflow-y-auto rounded-xl border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container-high py-1.5 shadow-xl">
        <CloseMenu.Provider value={close}>{children}</CloseMenu.Provider>
      </div>,
      document.body,
    )}
  </>
}
