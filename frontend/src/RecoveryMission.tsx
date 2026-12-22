import React, { forwardRef, useEffect, useImperativeHandle, useMemo, useRef, useState } from 'react'
import { currentLanguage, tr } from './i18n'
import { letterLimit } from './letters'
import {
  CUSTOM_RECOVERY_MINUTES, CUSTOM_RECOVERY_SPOONS, MAX_CUSTOM_RECOVERY_MISSIONS,
  recoveryMissionsFrom, type RecoveryMissionOption,
} from './recoveryMissions'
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

const icons = [
  'mic', 'edit', 'music_note', 'directions_walk', 'do_not_disturb_on',
  'menu_book', 'local_cafe', 'fitness_center', 'restaurant',
] as const

const dealerKey = 'dealer'
const builtinKey = (index: number) => `builtin:${index}`
const customKey = (id: string) => `custom:${id}`
const nothingKey = builtinKey(breaks.findIndex(([icon]) => icon === 'do_not_disturb_on'))
const builtinKeys = breaks.map((_, index) => builtinKey(index))
const baseOrder = [...builtinKeys, dealerKey]
const label = { ko: 3, en: 4, ja: 5 } as const

let missionSequence = 0
function newMissionId() {
  missionSequence += 1
  return `mission-${Date.now().toString(36)}-${missionSequence}`
}

type WheelEntry = {
  key: string
  title: string
  icon?: string
  minutes?: number
  spoons?: number
  wildcard?: boolean
  custom?: boolean
  dealer?: boolean
  optionId?: string
}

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
  recoveryMissions?: RecoveryMissionOption[]
  onRecoveryMissionsChange?: (missions: RecoveryMissionOption[]) => void
}

const RecoveryMission = forwardRef<RecoveryMissionHandle, Props>(function RecoveryMission({
  date, onAdd, onDone, snow = false, tabs, onBusyChange,
  recoveryMissions, onRecoveryMissionsChange,
}, ref): React.ReactElement {
  const [angle, setAngle] = useState(0)
  const [winner, setWinner] = useState<string | null>(null)
  const [choices, setChoices] = useState<string[]>([])
  const [pending, setPending] = useState<string[]>([])
  const [duration, setDuration] = useState(1600)
  const [busy, setBusy] = useState<'spin' | 'save' | null>(null)
  const [failed, setFailed] = useState(false)
  const [order, setOrder] = useState<string[]>(baseOrder)
  const [status, setStatus] = useState('')
  const [localCustom, setLocalCustom] = useState<RecoveryMissionOption[]>(() => recoveryMissionsFrom(recoveryMissions))
  const [newTitle, setNewTitle] = useState('')
  const dealer = useRef<HTMLDivElement>(null)
  const custom = recoveryMissions === undefined ? localCustom : recoveryMissions

  const builtinEntries: WheelEntry[] = breaks.map((activity, index) => ({
    key: builtinKey(index),
    icon: icons[index],
    wildcard: builtinKey(index) === nothingKey,
    title: activity[label[currentLanguage()]],
    minutes: activity[1],
    spoons: activity[2],
  }))
  const customEntries: WheelEntry[] = recoveryMissionsFrom(custom).map(option => ({
    key: customKey(option.id),
    title: option.title,
    minutes: option.minutes,
    spoons: option.spoons,
    custom: true,
    optionId: option.id,
  }))
  const dealerEntry: WheelEntry = {
    key: dealerKey,
    icon: 'style',
    wildcard: true,
    title: tr('딜러의 선택'),
    dealer: true,
  }
  const missionEntries = [...builtinEntries, ...customEntries]
  const entries = [...missionEntries, dealerEntry]
  const entryByKey = new Map(entries.map(entry => [entry.key, entry]))
  const entryKeysKey = entries.map(entry => entry.key).join('|')
  // 저장된 순서를 유지하면서 새로 추가된 미션은 판 끝에 붙인다.
  const wheelOrder = useMemo(() => {
    const keys = entryKeysKey.split('|')
    const present = new Set(keys)
    return [...order.filter(key => present.has(key)), ...keys.filter(key => !order.includes(key))]
  }, [order, entryKeysKey])
  const step = 360 / wheelOrder.length

  const item = winner === null ? null : entryByKey.get(winner) ?? null
  const titleFor = (activity: WheelEntry) =>
    activity.title + ' · ' + tr('{0}분', activity.minutes ?? CUSTOM_RECOVERY_MINUTES)
  const title = item ? titleFor(item) : ''
  const headline = item ? title : choices.length ? dealerEntry.title : ''
  const resultClass = !headline ? 'rw-result' : headline.length > 10 ? 'rw-result rw-picked rw-long' : 'rw-result rw-picked'
  const sectors = wheelOrder.map((key, slot) => {
    const color = entryByKey.get(key)?.wildcard ? 'var(--wild)' : slot % 2 ? 'var(--surface)' : 'var(--soft)'
    return `${color} ${step * slot}deg ${step * (slot + 1)}deg`
  }).join(', ')
  const trimmedTitle = newTitle.trim()
  const maxedOut = custom.length >= MAX_CUSTOM_RECOVERY_MISSIONS
  const duplicateTitle = !!trimmedTitle && entries.some(
    entry => !entry.dealer && entry.title.trim().toLowerCase() === trimmedTitle.toLowerCase(),
  )
  const canAddMission = !!trimmedTitle && !busy && !maxedOut && !duplicateTitle

  function updateCustom(next: RecoveryMissionOption[]) {
    if (recoveryMissions === undefined) setLocalCustom(next)
    onRecoveryMissionsChange?.(next)
  }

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
      setAngle(previous => landingAngle(previous, wheelOrder.length, wheelOrder.indexOf(next)))
      setPending(rest)
    }, duration)
    return () => clearTimeout(timer)
  }, [busy, pending, duration, wheelOrder])

  const choosing = busy === null && choices.length > 0 && winner === null
  useEffect(() => {
    if (choosing) dealer.current?.scrollIntoView?.({ block: 'nearest', behavior: reducedMotion() ? 'auto' : 'smooth' })
  }, [choosing])

  function spin() {
    if (busy) return
    // Both wildcards stay eligible even after a wildcard result.
    const pool = entries.filter(entry => entry.wildcard || entry.key !== winner)
    const next = pool[pickIndex(pool.length)]
    if (!next) return
    const bonus: string[] = []
    if (next.key === dealerKey) {
      const first = pickIndex(missionEntries.length)
      const second = pickIndex(missionEntries.length - 1)
      bonus.push(
        missionEntries[first].key,
        missionEntries[second >= first ? second + 1 : second].key,
      )
    }
    setStatus('')
    setDuration(reducedMotion() ? revealMs : 1600)
    setFailed(false)
    setWinner(next.key === dealerKey ? null : next.key)
    setChoices(bonus)
    setPending(bonus)
    setAngle(landingAngle(angle, wheelOrder.length, wheelOrder.indexOf(next.key)))
    setBusy('spin')
  }

  function shuffleBoard() {
    if (busy) return
    let next = shuffleItems(wheelOrder)
    for (let tries = 0; tries < 8 && wheelOrder.every((entry, i) => entry === next[i]); tries++) {
      next = shuffleItems(wheelOrder)
    }
    if (wheelOrder.every((entry, i) => entry === next[i])) next = [...wheelOrder.slice(1), wheelOrder[0]]
    setOrder(next)
    setWinner(null)
    setChoices([])
    setPending([])
    setAngle(0)
    setFailed(false)
    setStatus(tr('룰렛판의 위치를 섞었어요.'))
  }

  function addMission(event: React.FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (!canAddMission) return
    const option: RecoveryMissionOption = {
      id: newMissionId(),
      title: trimmedTitle,
      minutes: CUSTOM_RECOVERY_MINUTES,
      spoons: CUSTOM_RECOVERY_SPOONS,
    }
    updateCustom([...custom, option])
    setNewTitle('')
    setWinner(null)
    setChoices([])
    setPending([])
    setAngle(0)
    setFailed(false)
    setStatus(tr('{0} 추가 완료', trimmedTitle))
  }

  function removeMission(option: RecoveryMissionOption) {
    if (busy) return
    updateCustom(custom.filter(entry => entry.id !== option.id))
    setOrder(previous => previous.filter(key => key !== customKey(option.id)))
    setWinner(null)
    setChoices([])
    setPending([])
    setAngle(0)
    setFailed(false)
    setStatus(tr('{0} 삭제 완료', option.title))
  }

  useImperativeHandle(ref, () => ({ shuffle: shuffleBoard }))

  async function add() {
    if (!item || busy) return
    setBusy('save')
    if (await onAdd(title, item.spoons ?? CUSTOM_RECOVERY_SPOONS)) {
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
              : headline ? <><span className="rw-badge">{tr('당첨')}</span> <strong>{headline}</strong></> : tr('오늘 어떻게 쉬지?')}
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
                {wheelOrder.map((key, slot) => {
                  const entry = entryByKey.get(key)
                  if (!entry) return null
                  if (!entry.icon) {
                    return (
                      <span key={entry.key}
                        className="rw-recovery-label absolute inset-0 pt-[7%]"
                        style={{ transform: `rotate(${step * slot}deg)` }}>
                        <span className="rw-recovery-caption" style={{ transform: `rotate(${-step * slot}deg)` }}>
                          {entry.title}
                        </span>
                      </span>
                    )
                  }
                  return (
                    <span key={entry.key}
                      className={`rw-recovery-icon absolute inset-0 pt-[9%] text-2xl ${entry.wildcard ? 'text-light-secondary dark:text-dark-secondary' : ''}`}
                      style={{ transform: `rotate(${step * slot}deg)` }}>
                      <span className="material-symbols-outlined">{entry.icon}</span>
                    </span>
                  )
                })}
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
        <ul className="rw-items rw-recovery-options" aria-label={tr('회복 미션 목록')}>
          {entries.map(entry => {
            const selected = winner === entry.key && busy !== 'spin'
            return (
              <li key={entry.key} className={`${selected ? 'rw-selected' : ''}${entry.dealer ? ' rw-recovery-dealer-row' : ''}`}>
                {entry.icon && (
                  <span className="rw-recovery-option-icon material-symbols-outlined" aria-hidden="true">{entry.icon}</span>
                )}
                <span className="rw-recovery-option-text">
                  <span className="rw-name" dir="auto">{entry.title}</span>
                  <span className="rw-recovery-meta">
                    {entry.dealer
                      ? tr('두 번 돌려 나온 활동 중 하나를 고르세요.')
                      : <>{tr('{0}분', entry.minutes ?? CUSTOM_RECOVERY_MINUTES)} · {entry.spoons}{tr(' 점')}</>}
                  </span>
                </span>
                {entry.custom && entry.optionId && (
                  <button type="button" className="rw-remove" aria-label={tr('{0} 지우기', entry.title)} disabled={!!busy}
                    onClick={() => {
                      const option = custom.find(candidate => candidate.id === entry.optionId)
                      if (option) removeMission(option)
                    }}>
                    <svg aria-hidden="true" viewBox="0 0 20 20"><path d="m5.5 5.5 9 9m0-9-9 9" /></svg>
                  </button>
                )}
              </li>
            )
          })}
        </ul>
        <div aria-live="polite" className="rw-recovery-result">
          {choices.length > 0 && (busy !== 'spin' || pending.length < 2) && (
            <div ref={dealer} className="rw-recovery-dealer">
              <strong>{tr('딜러의 선택')}</strong>
              <p>{tr('두 번 돌려 나온 활동 중 하나를 고르세요.')}</p>
              {busy !== 'spin' && choices.map(key => {
                const choice = entryByKey.get(key)
                if (!choice) return null
                return (
                  <button type="button" key={key} disabled={!!busy} aria-pressed={winner === key}
                    onClick={() => { setWinner(key); setFailed(false) }}
                    className="rw-recovery-choice">
                    {titleFor(choice)} · {choice.spoons}{tr(' 점')}
                  </button>
                )
              })}
            </div>
          )}
          {winner === nothingKey && busy !== 'spin' && (
            <p className="rw-recovery-note">{tr('휴대폰을 뒤집어 놓고 15분 동안 아무것도 하지 마세요.')}</p>
          )}
          {!choices.length && item && busy !== 'spin' && (
            <p className="rw-recovery-score">{item.spoons}{tr(' 점')}</p>
          )}
          {failed && <p className="rw-error" role="alert">{tr('응답을 확인하지 못했어요. 잠시 후 다시 시도해 주세요.')}</p>}
          <p className="visually-hidden" aria-live="polite">{status}</p>
        </div>
        <div className="rw-recovery-actions">
          {item && busy !== 'spin' && (
            <button type="button" disabled={!!busy} onClick={add} className="rw-recovery-add">{tr('할 일 추가')}</button>
          )}
        </div>
        {maxedOut ? (
          <p className="rw-limit rw-recovery-limit">{tr('회복 미션은 {0}개까지 추가할 수 있어요.', MAX_CUSTOM_RECOVERY_MISSIONS)}</p>
        ) : (
          <form className="rw-add rw-recovery-add-form" onSubmit={addMission}>
            <input type="text" aria-label={tr('새 회복 미션')} value={newTitle} autoComplete="off" disabled={!!busy}
              placeholder={tr('회복 미션을 입력하세요')}
              {...letterLimit(newTitle, 30, setNewTitle)} />
            <button type="submit" disabled={!canAddMission}>
              <svg viewBox="0 0 20 20" aria-hidden="true"><path d="M10 4v12M4 10h12" /></svg>{tr('추가')}
            </button>
          </form>
        )}
      </section>
    </>
  )
})

export default RecoveryMission
