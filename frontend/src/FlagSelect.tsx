// 이 파일 한눈에 보기: FlagSelect.tsx
// 국기 그림이 들어가는 드롭다운이에요. <select>의 항목에는 그림을 넣을 수 없어서
// 버튼과 목록을 직접 만들었어요 (main 브랜치의 언어 선택 칸과 같은 방식).
// 마우스 없이도 열고 고를 수 있게 화살표·Home·End·Enter·Escape 키를 받아요.

import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react'
import CountryFlag from './CountryFlag'
import type { FlagChoice } from './settingsI18n'

type Props<T extends string> = {
  id: string
  label: string
  // PreferenceRow가 그리는 이름표의 id. 있으면 그 글자를 combobox의 이름으로 이어요.
  labelId?: string
  value: T
  options: FlagChoice<T>[]
  onChange: (value: T) => void
}

function FlagSelect<T extends string>({ id, label, labelId, value, options, onChange }: Props<T>) {
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(0)
  const wrapper = useRef<HTMLDivElement>(null)
  const optionKey = useId()
  const listId = `${id}-list`
  const valueId = `${id}-value`
  const optionId = (index: number) => `${id}-option-${index}-${optionKey.replace(/:/g, '')}`
  const current = options.find((option) => option.value === value) ?? options[0]
  const currentIndex = Math.max(0, options.findIndex((option) => option.value === value))

  function openList() {
    setActive(currentIndex)
    setOpen(true)
  }

  function choose(index: number) {
    const next = options[index]
    setOpen(false)
    if (next !== undefined && next.value !== value) onChange(next.value)
  }

  // 목록 바깥을 누르면 닫아요. 목록 안을 누르는 순간에는 닫히지 않아요.
  useEffect(() => {
    if (!open) return
    function closeOnOutside(event: PointerEvent) {
      if (!wrapper.current?.contains(event.target as Node)) setOpen(false)
    }
    document.addEventListener('pointerdown', closeOnOutside)
    return () => document.removeEventListener('pointerdown', closeOnOutside)
  }, [open])

  function onKeyDown(event: KeyboardEvent<HTMLButtonElement>) {
    if (!open) {
      if (event.key === 'ArrowDown' || event.key === 'ArrowUp' || event.key === 'Enter' || event.key === ' ') {
        event.preventDefault()
        openList()
      }
      return
    }
    const last = options.length - 1
    if (event.key === 'ArrowDown') setActive((index) => Math.min(index + 1, last))
    else if (event.key === 'ArrowUp') setActive((index) => Math.max(index - 1, 0))
    else if (event.key === 'Home') setActive(0)
    else if (event.key === 'End') setActive(last)
    else if (event.key === 'Enter' || event.key === ' ') choose(active)
    else if (event.key === 'Escape') setOpen(false)
    else if (event.key === 'Tab') {
      setOpen(false)
      return
    } else return
    event.preventDefault()
  }

  return (
    <div ref={wrapper} className={`relative w-[11.5rem] max-w-full shrink-0 ${open ? 'z-40' : 'z-10'}`}>
      <button
        type="button"
        id={id}
        role="combobox"
        aria-haspopup="listbox"
        aria-expanded={open}
        aria-controls={listId}
        aria-labelledby={labelId === undefined ? undefined : `${labelId} ${valueId}`}
        aria-label={labelId === undefined ? label : undefined}
        aria-activedescendant={open ? optionId(active) : undefined}
        onClick={() => (open ? setOpen(false) : openList())}
        onKeyDown={onKeyDown}
        className="flex min-h-11 w-full items-center gap-2 rounded-full border border-light-outline-variant bg-light-surface-container py-0 pl-3 pr-2.5 text-left transition-colors duration-state-change hover:bg-light-surface-container-high focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-light-primary dark:border-dark-outline-variant dark:bg-dark-surface-container-high dark:hover:bg-dark-surface-container-highest dark:focus-visible:outline-dark-primary"
      >
        <CountryFlag country={current.country} />
        <span
          id={valueId}
          className="min-w-0 flex-1 truncate font-label text-label-lg text-light-on-surface dark:text-dark-on-surface"
        >
          {current.label}
        </span>
        <span
          className={`material-symbols-outlined shrink-0 text-[20px] text-light-on-surface-variant transition-transform duration-state-change dark:text-dark-on-surface-variant ${open ? 'rotate-180' : ''}`}
          aria-hidden="true"
        >
          expand_more
        </span>
      </button>

      <ul
        id={listId}
        role="listbox"
        aria-labelledby={labelId}
        hidden={!open}
        onPointerDown={(event) => event.preventDefault()}
        onMouseDown={(event) => event.preventDefault()}
        className="absolute right-0 top-[calc(100%+6px)] z-30 w-max min-w-full max-w-[18rem] rounded-xl border border-light-outline-variant bg-light-surface-container-lowest p-1.5 shadow-lg dark:border-dark-outline-variant dark:bg-dark-surface-container-high"
      >
        {options.map((option, index) => {
          const selected = option.value === value
          return (
            <li
              key={option.value}
              id={optionId(index)}
              role="option"
              aria-selected={selected}
              onMouseEnter={() => setActive(index)}
              onClick={() => choose(index)}
              className={`flex min-h-11 cursor-pointer items-center gap-2.5 rounded-lg px-2.5 py-1.5 ${
                index === active ? 'bg-light-surface-container-high dark:bg-dark-surface-container-highest' : ''
              }`}
            >
              <CountryFlag country={option.country} />
              <span className="flex min-w-0 flex-1 flex-col">
                <span
                  className={`font-body text-body-md text-light-on-surface dark:text-dark-on-surface ${
                    selected ? 'font-semibold' : ''
                  }`}
                >
                  {option.label}
                </span>
                {option.secondary !== undefined && (
                  <span className="font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
                    {option.secondary}
                  </span>
                )}
              </span>
              {selected && (
                <span
                  className="material-symbols-outlined shrink-0 text-[18px] text-light-primary dark:text-dark-primary"
                  aria-hidden="true"
                >
                  check
                </span>
              )}
            </li>
          )
        })}
      </ul>
    </div>
  )
}

export default FlagSelect
