import React, { forwardRef, useEffect, useImperativeHandle, useState } from 'react'
import { currentLanguage, tr } from './i18n'
import { landingAngle, pickIndex, shuffleItems } from './roulette'
import { reducedMotion, revealMs } from './rouletteMotion'
import { RouletteSnow } from './RouletteSnow'
import { formatMonthDay } from './ui/utils/calendarUtils'
import './RecoveryMission.css'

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
const icons = [
  'mic', 'edit', 'music_note', 'directions_walk', 'do_not_disturb_on',
  'menu_book', 'local_cafe', 'fitness_center', 'restaurant', 'style',
] as const
const wheelIds = icons.map((_, i) => i)
const step = 360 / icons.length

export type RecoveryMissionHandle = {
  shuffle: () => void
}

interface Props {
  date: string
  onAdd: (title: string, spoons: number) => Promise<boolean>
  onDone?: () => void
  snow?: boolean
  tabs?: React.ReactNode
  onBusyChange?: (busy: boolean) => void
}

const RecoveryMission = forwardRef<RecoveryMissionHandle, Props>(function RecoveryMission({
  date, onAdd, onDone, snow = false, tabs, onBusyChange,
}, ref): React.ReactElement {
  const [angle, setAngle] = useState(0)
  const [winner, setWinner] = useState<number | null>(null)
  const [choices, setChoices] = useState<number[]>([])
  const [pending, setPending] = useState<number[]>([])
  const [duration, setDuration] = useState(1600)
  const [busy, setBusy] = useState<'spin' | 'save' | null>(null)
  const [failed, setFailed] = useState(false)
  const [order, setOrder] = useState<number[]>(wheelIds)
  const [status, setStatus] = useState('')
  const label = { ko: 3, en: 4, ja: 5 } as const
  const item = winner === null ? null : breaks[winner]
  const titleFor = (activity: typeof breaks[number]) =>
    activity[label[currentLanguage()]] + ' · ' + tr('{0}분', activity[1])
  const title = item ? titleFor(item) : ''
  const resultClass = !item ? 'rw-result' : title.length > 10 ? 'rw-result rw-picked rw-long' : 'rw-result rw-picked'
  const sectors = order.map((entry, slot) => {
    const color = isWildcard(entry) ? 'var(--wild)' : slot % 2 ? 'var(--surface)' : 'var(--soft)'
    return `${color} ${step * slot}deg ${step * (slot + 1)}deg`
  }).join(', ')

  useEffect(() => {
    onBusyChange?.(busy !== null)
  }, [busy, onBusyChange])

  useEffect(() => {
    if (busy !== 'spin') return
    const timer = setTimeout(() => {
      if (!pending.length) {
        setBusy(null)
        return
      }
      const [next, ...rest] = pending
      setAngle(previous => landingAngle(previous, icons.length, order.indexOf(next)))
      setPending(rest)
    }, duration)
    return () => clearTimeout(timer)
  }, [busy, pending, duration, order])

  function spin() {
    if (busy) return
    // Both wildcards stay eligible even after a wildcard result.
    const pool = wheelIds.filter(i => isWildcard(i) || i !== winner)
    const next = pool[pickIndex(pool.length)]
    const bonus: number[] = []
    if (next === dealer) {
      const first = pickIndex(breaks.length)
      const second = pickIndex(breaks.length - 1)
      bonus.push(first, second >= first ? second + 1 : second)
    }
    setStatus('')
    setDuration(reducedMotion() ? revealMs : 1600)
    setFailed(false)
    setWinner(next === dealer ? null : next)
    setChoices(bonus)
    setPending(bonus)
    setAngle(landingAngle(angle, icons.length, order.indexOf(next)))
    setBusy('spin')
  }

  function shuffleBoard() {
    if (busy) return
    let next = shuffleItems(order)
    for (let tries = 0; tries < 8 && order.every((entry, i) => entry === next[i]); tries++) {
      next = shuffleItems(order)
    }
    if (order.every((entry, i) => entry === next[i])) next = [...order.slice(1), order[0]]
    setOrder(next)
    setWinner(null)
    setChoices([])
    setPending([])
    setAngle(0)
    setFailed(false)
    setStatus(tr('룰렛판의 위치를 섞었어요.'))
  }

  useImperativeHandle(ref, () => ({ shuffle: shuffleBoard }))

  async function add() {
    if (!item || busy) return
    setBusy('save')
    if (await onAdd(title, item[2])) {
      if (onDone) onDone()
      else setBusy(null)
    } else {
      setBusy(null)
      setFailed(true)
    }
  }

  return (
    <>
      <section className="rw-stage rw-recovery-stage rw-recovery" aria-label={tr('회복 미션')}>
        <RouletteSnow show={snow} />
        <div className="rw-headline">
          <p className={resultClass} role="status" aria-atomic="true">
            {busy === 'spin' ? tr('고르는 중...')
              : item ? <><span className="rw-badge">{tr('당첨')}</span> <strong>{title}</strong></> : ''}
          </p>
        </div>
        <div className="rw-orbit">
          <div className={`rw-wheel${busy === 'spin' ? ' rw-spinning' : ''}`}>
            <div className="rw-frame">
              <div className="rw-disc"
                style={{
                  transition: duration === revealMs ? 'opacity 200ms ease-out' : `transform ${duration}ms ease-out`,
                  opacity: busy === 'spin' && duration === revealMs ? 0.4 : 1,
                  transform: `rotate(${angle}deg)`,
                  background: `conic-gradient(from -${step / 2}deg, ${sectors})`,
                }}>
                {order.map((entry, slot) => (
                  <span key={entry}
                    className={`rw-recovery-icon absolute inset-0 pt-[9%] text-2xl ${isWildcard(entry) ? 'text-light-secondary dark:text-dark-secondary' : ''}`}
                    style={{ transform: `rotate(${step * slot}deg)` }}>
                    <span className="material-symbols-outlined">{icons[entry]}</span>
                  </span>
                ))}
              </div>
            </div>
            <svg className="rw-pin" viewBox="0 0 48 58" aria-hidden="true">
              <path d="M5 24a20 20 0 1 1 38 0L28 53q-4 6-8 0Z" fill="var(--pin)" stroke="#fff" strokeWidth="3" />
              <path d="M11 19q1-9 11-11" fill="none" stroke="white" strokeOpacity="0.55" strokeWidth="3" strokeLinecap="round" />
              <circle cx="24" cy="21" r="6.5" fill="white" />
            </svg>
            <button type="button" className="rw-spin" aria-label={tr('룰렛 돌리기')} disabled={!!busy} onClick={spin}>
              {busy === 'spin' ? tr('선택 중') : item || choices.length ? tr('다시 돌리기') : tr('돌리기')}
            </button>
          </div>
        </div>
      </section>
      <section className="rw-editor rw-recovery-editor rw-recovery" aria-labelledby="rw-list-heading">
        <div className="rw-list-heading">
          <h2 id="rw-list-heading">{tr('회복 미션')}</h2>
          <span className="rw-recovery-date">{formatMonthDay(date)}</span>
        </div>
        {tabs}
        <div aria-live="polite" className="rw-recovery-result">
          {choices.length > 0 && (busy !== 'spin' || pending.length < 2) && (
            <div className="rw-recovery-dealer">
              <strong>{tr('딜러의 선택')}</strong>
              <p>{tr('두 번 돌려 나온 활동 중 하나를 고르세요.')}</p>
              {busy !== 'spin' && choices.map(i => (
                <button type="button" key={i} disabled={!!busy} aria-pressed={winner === i}
                  onClick={() => { setWinner(i); setFailed(false) }}
                  className="rw-recovery-choice">
                  {titleFor(breaks[i])} · {breaks[i][2]}{tr(' 이슬')}
                </button>
              ))}
            </div>
          )}
          {winner === nothing && busy !== 'spin' && (
            <p className="rw-recovery-note">{tr('휴대폰을 뒤집어 놓고 15분 동안 아무것도 하지 마세요.')}</p>
          )}
          {!choices.length && item && busy !== 'spin' && (
            <p className="rw-recovery-score">{item[2]}{tr(' 이슬')}</p>
          )}
          {failed && <p className="rw-error" role="alert">{tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.')}</p>}
          <p className="visually-hidden" aria-live="polite">{status}</p>
        </div>
        <div className="rw-recovery-actions">
          {item && busy !== 'spin' && (
            <button type="button" disabled={!!busy} onClick={add} className="rw-recovery-add">{tr('할 일 추가')}</button>
          )}
        </div>
      </section>
    </>
  )
})

export default RecoveryMission
