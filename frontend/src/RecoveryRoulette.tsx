import React, { useEffect, useRef, useState } from 'react'
import { currentLanguage, tr } from './i18n'
import { landingAngle, pickIndex } from './roulette'
import { reducedMotion, revealMs } from './rouletteMotion'
import { formatMonthDay } from './ui/utils/calendarUtils'

const breaks = [
  ['mic', 5, -0.5, '친구에게 음성 메시지 보내기', 'Send a friend a voice note', '友達に音声メッセージを送る'],
  ['edit', 10, -0.5, '생각을 종이에 쏟아내기', 'Write down everything on your mind', '思いつくことを紙に書き出す'],
  ['music_note', 15, -1, '다섯 곡 플레이리스트 만들기', 'Make a five-song playlist', '5曲のプレイリストを作る'],
  ['directions_walk', 20, -1.5, '가볍게 산책하기', 'Take an easy walk', 'のんびり散歩する'],
  ['do_not_disturb_on', 15, -1, '마음 편히 아무것도 하지 않기', 'Guilt-Free Nothing', '気兼ねなく何もしない'],
  ['menu_book', 30, -1.5, '책 한 챕터 읽기', 'Read a chapter', '本を一章読む'],
  ['local_cafe', 60, -2, '친구와 커피 마시기', 'Catch up over coffee', '友達とカフェで話す'],
  ['fitness_center', 90, -2.5, '운동 후 스트레칭하기', 'Work out and stretch', '運動してストレッチする'],
  ['restaurant', 120, -3, '친구와 함께 요리하기', 'Cook with a friend', '友達と料理する'],
] as const

const dealer = breaks.length
const nothing = breaks.findIndex(([icon]) => icon === 'do_not_disturb_on')
const isWildcard = (index: number) => index === nothing || index === dealer
const icons = [...breaks.map(([icon]) => icon), 'style']
const step = 360 / icons.length
const sectors = icons.map((_, i) => {
  const color = isWildcard(i) ? 'var(--wild)' : i % 2 ? 'var(--surface)' : 'var(--soft)'
  return `${color} ${step * i}deg ${step * (i + 1)}deg`
}).join(', ')

interface Props {
  date: string
  onClose: () => void
  onAdd: (title: string, spoons: number) => Promise<boolean>
}

export default function RecoveryRoulette({ date, onClose, onAdd }: Props): React.ReactElement {
  const dialog = useRef<HTMLDialogElement>(null)
  const [angle, setAngle] = useState(0)
  const [winner, setWinner] = useState<number | null>(null)
  const [choices, setChoices] = useState<number[]>([])
  const [pending, setPending] = useState<number[]>([])
  const [duration, setDuration] = useState(1600)
  const [busy, setBusy] = useState<'spin' | 'save' | null>(null)
  const [failed, setFailed] = useState(false)
  const label = { ko: 3, en: 4, ja: 5 } as const
  const item = winner === null ? null : breaks[winner]
  const titleFor = (activity: typeof breaks[number]) =>
    activity[label[currentLanguage()]] + ' · ' + tr('{0}분', activity[1])
  const title = item ? titleFor(item) : ''

  useEffect(() => {
    const el = dialog.current!
    el.showModal()
    return () => el.close()
  }, [])

  useEffect(() => {
    if (busy !== 'spin') return
    const timer = setTimeout(() => {
      if (!pending.length) {
        setBusy(null)
        return
      }
      const [next, ...rest] = pending
      setAngle(previous => landingAngle(previous, icons.length, next))
      setPending(rest)
    }, duration)
    return () => clearTimeout(timer)
  }, [busy, pending, duration])

  function spin() {
    // Both wildcards stay eligible even after a wildcard result.
    const pool = icons.map((_, i) => i).filter(i => isWildcard(i) || i !== winner)
    const next = pool[pickIndex(pool.length)]
    const bonus: number[] = []
    if (next === dealer) {
      const first = pickIndex(breaks.length)
      const second = pickIndex(breaks.length - 1)
      bonus.push(first, second >= first ? second + 1 : second)
    }
    setDuration(reducedMotion() ? revealMs : 1600)
    setFailed(false)
    setWinner(next === dealer ? null : next)
    setChoices(bonus)
    setPending(bonus)
    setAngle(landingAngle(angle, icons.length, next))
    setBusy('spin')
  }

  async function add() {
    if (!item || busy) return
    setBusy('save')
    if (await onAdd(title, item[2])) onClose()
    else {
      setBusy(null)
      setFailed(true)
    }
  }

  return (
    <dialog ref={dialog} aria-label={tr('회복 룰렛')} onCancel={e => { e.preventDefault(); if (!busy || busy === 'spin') onClose() }}
      className="m-auto w-[min(92vw,380px)] rounded-3xl p-5 text-center bg-light-surface-container-lowest dark:bg-dark-surface-container text-light-on-surface dark:text-dark-on-surface backdrop:bg-black/40">
      <header className="flex items-center justify-between">
        <h2 className="font-semibold">{tr('회복 룰렛')}</h2>
        <button type="button" aria-label={tr('닫기')} disabled={busy === 'save'} onClick={onClose} className="material-symbols-outlined p-1">close</button>
      </header>
      <p className="text-sm">{formatMonthDay(date)}</p>
      <div aria-hidden="true" className="relative mx-auto my-5 w-[min(65vw,34vh,240px)] aspect-square">
        <div className="absolute inset-0 rounded-full text-light-tertiary dark:text-dark-tertiary
            [--soft:var(--color-light-tertiary-soft)] dark:[--soft:var(--color-dark-tertiary-soft)]
            [--surface:var(--color-light-surface-container-high)] dark:[--surface:var(--color-dark-surface-container-high)]
            [--wild:var(--color-light-secondary-soft)] dark:[--wild:var(--color-dark-secondary-soft)]"
          style={{
            transition: duration === revealMs ? 'opacity 200ms ease-out' : `transform ${duration}ms ease-out`,
            opacity: busy === 'spin' && duration === revealMs ? 0.4 : 1,
            transform: `rotate(${angle}deg)`,
            background: `conic-gradient(from -${step / 2}deg, ${sectors})` }}>
          {icons.map((icon, i) => (
            <span key={icon} className={`absolute inset-0 pt-[9%] text-2xl ${isWildcard(i) ? 'text-light-secondary dark:text-dark-secondary' : ''}`} style={{ transform: `rotate(${step * i}deg)` }}><span className="material-symbols-outlined">{icon}</span></span>
          ))}
          <span className="absolute inset-[39%] rounded-full bg-light-surface-container-lowest dark:bg-dark-surface-container grid place-items-center"><span className="material-symbols-outlined">spa</span></span>
        </div>
        <span className="absolute -top-3 left-1/2 -translate-x-1/2 text-light-tertiary dark:text-dark-tertiary text-2xl">▼</span>
      </div>
      <div aria-live="polite" className="mb-4 min-h-12">
        {busy === 'spin' && <p role="status">{tr('고르는 중...')}</p>}
        {choices.length > 0 && (busy !== 'spin' || pending.length < 2) && (
          <div className="space-y-2">
            <strong className="text-light-secondary dark:text-dark-secondary">{tr('딜러의 선택')}</strong>
            <p className="text-sm">{tr('두 번 돌려 나온 활동 중 하나를 고르세요.')}</p>
            {busy !== 'spin' && choices.map(i => (
              <button type="button" key={i} disabled={!!busy} aria-pressed={winner === i}
                onClick={() => { setWinner(i); setFailed(false) }}
                className="block w-full rounded-xl border border-light-outline-variant dark:border-dark-outline-variant p-2 aria-pressed:bg-light-tertiary-soft dark:aria-pressed:bg-dark-tertiary-soft aria-pressed:border-light-tertiary dark:aria-pressed:border-dark-tertiary">
                {titleFor(breaks[i])} · {breaks[i][2]}{tr(' 이슬')}
              </button>
            ))}
          </div>
        )}
        {winner === nothing && busy !== 'spin' && <p className="text-sm">{tr('휴대폰을 뒤집어 놓고 15분 동안 아무것도 하지 마세요.')}</p>}
        {!choices.length && item && busy !== 'spin' && <><strong>{title}</strong><p className="text-light-tertiary dark:text-dark-tertiary">{item[2]}{tr(' 이슬')}</p></>}
        {failed && <p role="alert">{tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.')}</p>}
      </div>
      <div className="flex gap-2">
        <button type="button" disabled={!!busy} onClick={spin} className="flex-1 rounded-full border py-3 disabled:opacity-50">{tr(item || choices.length ? '다시 돌리기' : '돌리기')}</button>
        {item && busy !== 'spin' && <button type="button" disabled={!!busy} onClick={add} className="flex-1 rounded-full bg-light-tertiary dark:bg-dark-tertiary text-light-on-tertiary dark:text-dark-on-tertiary py-3 disabled:opacity-50">{tr('할 일 추가')}</button>}
      </div>
    </dialog>
  )
}
