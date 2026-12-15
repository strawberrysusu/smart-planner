import { useState, type KeyboardEvent } from 'react'
import { LANGUAGES, readLanguage, saveLanguage, type LanguageCode } from './language'
import './LanguageSettings.css'

function LanguageSettings() {
  const [selected, setSelected] = useState<LanguageCode>(readLanguage)
  const [open, setOpen] = useState(false)
  const [active, setActive] = useState(0)
  const [error, setError] = useState('')
  const [status, setStatus] = useState('')
  const current = LANGUAGES.find((language) => language.code === selected) ?? LANGUAGES[0]

  function openList() {
    setActive(LANGUAGES.indexOf(current))
    setOpen(true)
  }

  function choose(index: number) {
    const next = LANGUAGES[index]
    setOpen(false)
    setError('')
    setStatus('')
    if (next.code === selected) return
    if (!saveLanguage(next.code)) {
      setError('이 브라우저에 저장하지 못했어요. 브라우저의 저장 공간 설정을 확인해 주세요.')
      return
    }
    setSelected(next.code)
    setStatus(`언어를 ${next.koreanName}로 골랐어요.`)
  }

  function onKeyDown(event: KeyboardEvent) {
    if (!open) {
      if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
        event.preventDefault()
        openList()
      }
      return
    }
    const last = LANGUAGES.length - 1
    if (event.key === 'ArrowDown') setActive((index) => Math.min(index + 1, last))
    else if (event.key === 'ArrowUp') setActive((index) => Math.max(index - 1, 0))
    else if (event.key === 'Home') setActive(0)
    else if (event.key === 'End') setActive(last)
    else if (event.key === 'Enter' || event.key === ' ') choose(active)
    else if (event.key === 'Escape') setOpen(false)
    else return
    event.preventDefault()
  }

  return (
    <section className="panel" aria-labelledby="language-title">
      <h2 id="language-title">언어</h2>
      <div className="language-select">
        <button
          type="button"
          role="combobox"
          className="language-trigger"
          aria-labelledby="language-title language-value"
          aria-haspopup="listbox"
          aria-expanded={open}
          aria-controls="language-list"
          aria-activedescendant={open ? `language-${LANGUAGES[active].code}` : undefined}
          onClick={() => (open ? setOpen(false) : openList())}
          onKeyDown={onKeyDown}
          onBlur={() => setOpen(false)}
        >
          <Flag code={current.code} />
          <span id="language-value">{current.name}</span>
          <span className="material-symbols-outlined language-arrow" aria-hidden="true">
            expand_more
          </span>
        </button>
        <ul
          id="language-list"
          role="listbox"
          className="language-list"
          aria-labelledby="language-title"
          hidden={!open}
          onMouseDown={(event) => event.preventDefault()}
        >
          {LANGUAGES.map((language, index) => (
            <li
              key={language.code}
              id={`language-${language.code}`}
              role="option"
              className={index === active ? 'language-option active' : 'language-option'}
              aria-selected={language.code === selected}
              onClick={() => choose(index)}
              onMouseEnter={() => setActive(index)}
            >
              <Flag code={language.code} />
              <span>{language.name}</span>
              {language.name !== language.koreanName && <small>{language.koreanName}</small>}
              {language.code === selected && (
                <span className="material-symbols-outlined language-check" aria-hidden="true">
                  check
                </span>
              )}
            </li>
          ))}
        </ul>
      </div>
      {selected !== 'ko' && (
        <p className="notice-box">
          {current.koreanName} 번역은 아직 준비 중이라 화면은 한국어로 나와요. 고른 언어는 기억해 둘게요.
        </p>
      )}
      {error !== '' && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <p className="status" role="status">
        {status}
      </p>
    </section>
  )
}

function Flag({ code }: { code: LanguageCode }) {
  if (code === 'ko') {
    return (
      <svg className="flag" viewBox="-72 -48 144 96" aria-hidden="true">
        <path fill="#fff" d="M-72-48H72v96H-72z" />
        <g stroke="#000" strokeWidth="4">
          <path
            transform="rotate(33.69)"
            d="M-50-12v24m6 0v-24m6 0v24m76 0V1m0-2v-11m6 0v11m0 2v11m6 0V1m0-2v-11"
          />
          <path
            transform="rotate(-33.69)"
            d="M-50-12v24m6 0V1m0-2v-11m6 0v24m76 0V1m0-2v-11m6 0v24m6 0V1m0-2v-11"
          />
        </g>
        <g transform="rotate(33.69)">
          <circle r="24" fill="#cd2e3a" />
          <path fill="#0047a0" d="M-24 0a12 12 0 0 0 24 0a12 12 0 0 1 24 0a24 24 0 0 1-48 0z" />
        </g>
      </svg>
    )
  }
  if (code === 'ja') {
    return (
      <svg className="flag" viewBox="0 0 30 20" aria-hidden="true">
        <path fill="#fff" d="M0 0h30v20H0z" />
        <circle cx="15" cy="10" r="6" fill="#bc002d" />
      </svg>
    )
  }
  return (
    <svg className="flag" viewBox="0 0 39 26" aria-hidden="true">
      <path fill="#fff" d="M0 0h39v26H0z" />
      <path stroke="#b31942" strokeWidth="2" d="M0 1h39M0 5h39M0 9h39M0 13h39M0 17h39M0 21h39M0 25h39" />
      <path fill="#0a3161" d="M0 0h15.6v14H0z" />
      <path
        stroke="#fff"
        strokeWidth=".9"
        strokeLinecap="round"
        strokeDasharray="0 2.6"
        d="M1.3 1.4h13.1M1.3 4.2h13.1M1.3 7h13.1M1.3 9.8h13.1M1.3 12.6h13.1M2.6 2.8h10.5M2.6 5.6h10.5M2.6 8.4h10.5M2.6 11.2h10.5"
      />
    </svg>
  )
}

export default LanguageSettings
