import { pendingRequest, type PendingRequest } from './requestIds'
import { useEffect, useLayoutEffect, useRef, useState } from 'react'
import { api, isStale } from './api'
import { letterLimit } from './letters'
import { landingAngle, pickIndex, shuffleItems } from './roulette'
import { reducedMotion, revealMs } from './rouletteMotion'
import type { RecommendCategory, RecommendData, RecommendItem } from './types'
import RouletteWheel from './RouletteWheel'
import './RecommendPage.css'
import { tr, trPreset } from './i18n'

function keepCategory(previous: number | null, categories: RecommendCategory[]) {
  return categories.find(c => c.id === previous)?.id ?? categories.find(c => c.name === '메뉴')?.id ?? categories[0]?.id ?? null
}

function Snowflake() {
  return (
    <svg viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" strokeWidth="1.65" strokeLinecap="round" strokeLinejoin="round">
      {[0, 60, 120].map(angle => <path key={angle} transform={`rotate(${angle} 12 12)`} d="M12 1v22M9 3l3 3 3-3M9 21l3-3 3 3" />)}
    </svg>
  )
}

const snowflakes = Array.from({ length: 32 }, (_, i) => (
  <i key={i} style={{ left: (i * 37 % 97 + 1) + '%', animationDuration: (10 + i * 7 % 9) + 's',
    animationDelay: -(i * 0.618 % 1) * (10 + i * 7 % 9) + 's' }}>
    {i % 4 === 0 && <Snowflake />}
  </i>
))

function initialSnow() {
  const winter = [11, 0, 1].includes(new Date().getMonth())
  try {
    const saved = localStorage.getItem('roulette.snow')
    return saved === null ? winter : saved === 'on'
  } catch { return winter }
}

function RecommendPage() {
  const [snow, setSnow] = useState(initialSnow)

  function toggleSnow() {
    setSnow(!snow)
    try { localStorage.setItem('roulette.snow', snow ? 'off' : 'on') } catch { return }
  }

  const [data, setData] = useState<RecommendData | null>(null)
  const [loadError, setLoadError] = useState('')
  const [categoryId, setCategoryId] = useState<number | null>(null)
  const [reloadKey, setReloadKey] = useState(0)
  const [newTitle, setNewTitle] = useState('')
  const [listError, setListError] = useState('')
  const [listStatus, setListStatus] = useState('')
  const [busy, setBusy] = useState(false)
  const [shuffled, setShuffled] = useState<RecommendItem[] | null>(null)
  const [angle, setAngle] = useState(0)
  const [spinning, setSpinning] = useState(false)
  const [picked, setPicked] = useState<RecommendItem | null>(null)
  const pending = useRef<PendingRequest<{ categoryId: number; title: string }> | null>(null)
  const latest = useRef(0)
  const page = useRef<HTMLDivElement>(null)
  const list = useRef<HTMLUListElement>(null)
  const input = useRef<HTMLInputElement>(null)

  function update(next: RecommendData) {
    setData(next)
    setCategoryId(previous => keepCategory(previous, next.categories))
    setShuffled(null)
    setAngle(0)
    setPicked(null)
    setLoadError('')
  }

  useEffect(() => {
    let cancelled = false
    const mine = ++latest.current
    async function load() {
      let result = await api<RecommendData>('GET', '/api/recommend')
      if (cancelled || mine !== latest.current) return
      if (result.ok && result.data && !result.data.ready) {
        result = await api<RecommendData>('POST', '/api/recommend/start')
      }
      if (cancelled || mine !== latest.current) return
      if (result.ok && result.data) update(result.data)
      else setLoadError(result.message || tr('목록을 불러오지 못했어요.'))
      setBusy(false)
    }
    load()
    return () => { cancelled = true }
  }, [reloadKey])

  useEffect(() => {
    if (!spinning) return
    const fallback = setTimeout(() => setSpinning(false), reducedMotion() ? revealMs : 3300)
    return () => clearTimeout(fallback)
  }, [spinning])

  const category = data?.categories.find(c => c.id === categoryId)
  const items = shuffled ?? category?.items ?? []
  const locked = busy || spinning || !!loadError
  const winner = spinning ? null : picked
  const food = category?.name === '메뉴'
  const count = category?.items.length ?? 0
  const canAdd = data && count < data.itemLimit
  const resultClass = !winner ? 'rw-result' : trPreset(winner.title).length > 10 ? 'rw-result rw-picked rw-long' : 'rw-result rw-picked'

  useLayoutEffect(() => {
    const panel = page.current
    if (!panel?.closest('dialog[open]')) return
    const active = document.activeElement
    if (active === document.body || (panel.contains(active) && active?.matches(':disabled'))) {
      panel.focus({ preventScroll: true })
    }
  }, [locked, data])

  function chooseCategory(id: number) {
    if (locked || id === categoryId) return
    setCategoryId(id)
    setPicked(null)
    setShuffled(null)
    setAngle(0)
    setNewTitle('')
    setListError('')
    setListStatus('')
  }

  function shuffleBoard() {
    if (locked || items.length < 2) return
    const offset = Math.round(angle * items.length / 360) % items.length
    let next = shuffleItems(items)
    while (items.every((item, i) => item.id === next[(i + offset) % items.length].id)) {
      next = shuffleItems(items)
    }
    setShuffled(next)
    setPicked(null)
    setAngle(0)
    setListStatus(tr('룰렛판의 위치를 섞었어요.'))
  }

  function startSpin() {
    if (!items.length || locked) return
    const final = pickIndex(items.length)
    setPicked(items[final])
    setAngle(landingAngle(angle, items.length, final))
    setSpinning(!reducedMotion() || window.innerWidth < 768 || window.matchMedia('(pointer: coarse)').matches)
    setListStatus('')
  }

  async function change(method: 'POST' | 'DELETE', path: string, body: unknown, done: string) {
    if (locked) return
    const mine = ++latest.current
    setBusy(true)
    setListError('')
    setListStatus('')
    const result = await api<RecommendData>(method, path, body)
    if (mine !== latest.current) return
    if (result.ok && result.data) {
      update(result.data)
      setListStatus(done)
      if (method === 'POST') {
        pending.current = null
        setNewTitle('')
        window.requestAnimationFrame(() => {
          if (list.current) list.current.scrollTop = list.current.scrollHeight
          if (!window.matchMedia?.('(pointer: coarse)').matches) input.current?.focus({ preventScroll: true })
        })
      }
    } else {
      setListError(result.message)
      if (isStale(result, [404, 409])) {
        setReloadKey(n => n + 1)
        return
      }
    }
    setBusy(false)
  }

  function addItem(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const title = newTitle.trim()
    if (!category || !canAdd || !title || locked) return
    pending.current = pendingRequest(pending.current, { categoryId: category.id, title })
    change('POST', `/api/recommend/categories/${category.id}/items`, { title, requestId: pending.current.requestId }, tr('{0} 추가 완료', title))
  }

  return (
    <div className="rw-page" ref={page} tabIndex={-1}>
      <header className="rw-header">
        <svg aria-hidden="true" viewBox="0 0 36 36" fill="none">
          <circle cx="18" cy="19" r="15" fill="currentColor" />
          <circle cx="18" cy="19" r="10.5" stroke="var(--paper)" strokeWidth="3" strokeDasharray="7 4" />
          <circle cx="18" cy="19" r="3.4" fill="var(--paper)" />
          <path d="M13 3Q18 -1 23 3L18 11Z" fill="currentColor" stroke="var(--paper)" strokeWidth="1.4" />
        </svg>
        <h1>{tr('추천 룰렛')}</h1>
        <button type="button" className="rw-snow-toggle" aria-label={tr('눈 효과')} aria-pressed={snow}
          title={snow ? tr('눈 효과 끄기') : tr('눈 효과 켜기')} onClick={toggleSnow}>
          <Snowflake />
        </button>
        {category && (
          <button type="button" className="rw-shuffle" disabled={locked || items.length < 2}
            onClick={shuffleBoard} title={tr('목록은 그대로 두고 룰렛판의 위치만 섞기')}>
            <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round">
              <path d="M3 6h3c5 0 7 12 12 12h3m-3-3 3 3-3 3M3 18h3c2 0 3-1 4-3m4-6c1-2 2-3 4-3h3m-3-3 3 3-3 3" />
            </svg>
            {tr('판 섞기')}
          </button>
        )}
      </header>
      {loadError && <div className="rw-notice" role="alert">{loadError} <button type="button" onClick={() => setReloadKey(n => n + 1)}>{tr('다시 시도')}</button></div>}
      {!data && !loadError && <p className="rw-notice">{tr('룰렛을 준비하고 있어요.')}</p>}
      {data && !category && <p className="rw-notice">{tr('추천 목록이 아직 준비되지 않았어요.')}</p>}
      {data && category && (
        <div className="rw-layout">
          <section className="rw-stage" aria-label={tr('추천 룰렛판')}>
            {snow && <div className="rw-snow" aria-hidden="true">{snowflakes}</div>}
            <div className="rw-headline">
              <p className={resultClass} role="status" aria-atomic="true">
                {spinning ? tr('고르는 중...') : winner ? <><span className="rw-badge">{tr('당첨')}</span> {trPreset(winner.title)}</> : !category.items.length ? tr('항목을 추가해 주세요') : food ? tr('오늘 뭐 먹지?') : tr('오늘 뭐 하지?')}
              </p>
            </div>
            <div className="rw-orbit">
              <RouletteWheel items={items} angle={angle} winner={winner?.id ?? null}
                spinning={spinning} locked={locked} onSpin={startSpin} onStop={() => setSpinning(false)} />
            </div>
          </section>
          <section className="rw-editor" aria-labelledby="rw-list-heading">
            <div className="rw-list-heading">
              <h2 id="rw-list-heading">{tr('룰렛 목록')}</h2>
              <span><b>{count}</b>{count > data.itemLimit ? tr('개') : ` / ${data.itemLimit}`}</span>
            </div>
            <div className="rw-tabs" role="radiogroup" aria-label={tr('추천 목록')}>
              {data.categories.map(c => (
                <label key={c.id}>
                  <input type="radio" name="recommend-category" value={c.id} checked={c.id === category.id}
                    disabled={locked} onChange={() => chooseCategory(c.id)} />
                  <span>{trPreset(c.name)}</span>
                </label>
              ))}
            </div>
            <ul className="rw-items" key={category.id} ref={list} aria-label={trPreset(category.name)}>
              {category.items.map(item => (
                <li key={item.id} className={winner?.id === item.id ? 'rw-selected' : ''}>
                  <span className="rw-name" dir="auto">{trPreset(item.title)}</span>
                  <button type="button" className="rw-remove" aria-label={tr('{0} 지우기', trPreset(item.title))} disabled={locked}
                    onClick={() => change('DELETE', `/api/recommend/items/${item.id}`, undefined, tr('{0} 삭제 완료', trPreset(item.title)))}>
                    <svg aria-hidden="true" viewBox="0 0 20 20"><path d="m5.5 5.5 9 9m0-9-9 9" /></svg>
                  </button>
                </li>
              ))}
            </ul>
            {!canAdd ? (
              <p className="rw-limit">{tr('항목이 {0}개 미만일 때만 추가할 수 있어요. {1}개를 지우면 하나 더 넣을 수 있어요.', data.itemLimit, count - data.itemLimit + 1)}</p>
            ) : (
              <form className="rw-add" onSubmit={addItem}>
                <input ref={input} type="text" aria-label={tr('새 항목')} value={newTitle} autoComplete="off" disabled={locked}
                  placeholder={food ? tr('먹고 싶은 메뉴를 입력하세요') : tr('새 항목을 입력하세요')}
                  {...letterLimit(newTitle, data.titleMax, setNewTitle)} />
                <button type="submit" disabled={locked || !newTitle.trim()}>
                  <svg viewBox="0 0 20 20" aria-hidden="true"><path d="M10 4v12M4 10h12" /></svg>{tr('추가')}
                </button>
              </form>
            )}
            {listError && <p className="rw-error" role="alert">{listError}</p>}
            <p className="visually-hidden" aria-live="polite">{listStatus}</p>
          </section>
        </div>
      )}
    </div>
  )
}

export default RecommendPage
