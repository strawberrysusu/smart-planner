import { useEffect, useState, type ReactNode } from 'react'
import type { KokedamaHealth } from './kokedamaHealth'
import './InteractiveKokedama.css'
import { tr } from './i18n'
import Kokedama, { type Care } from './Kokedama'
import MossScene from './MossScene'
import { STAGE_NAMES, describe } from './kokedamaNames'
import type { KokedamaView } from './types'


export default function InteractiveKokedama({ view, health, care, hydrated, title, onTap }: {
  view: KokedamaView
  health?: KokedamaHealth
  care?: Care
  hydrated?: boolean
  title?: ReactNode
  onTap?: () => void
}) {
  const [watering, setWatering] = useState(!!hydrated)
  useEffect(() => {
    if (!hydrated) return
    const timer = window.setTimeout(() => setWatering(false), 4200)
    return () => window.clearTimeout(timer)
  }, [hydrated])
  const [awake, setAwake] = useState(false)
  const [taps, setTaps] = useState(0)
  if (care && (!awake || taps)) {
    setAwake(true)
    setTaps(0)
  }
  const attached = view.accessories.filter((each) => each.attached).map((each) => each.item)
  const sleepy = health?.tone === 'excess' || (!hydrated && view.stage === 'EARLY' && view.waterUsed === 0)
  const rocks = taps - (!awake && sleepy ? 1 : 0)
  const sleeping = rocks < 0 && !watering
  const motion = sleeping ? undefined : rocks > 0 ? rocks : taps ? 'wake' : 'idle'
  const hint = sleeping ? tr('눌러서 깨우기') : tr('눌러서 흔들기')
  return (
    <>
      <MossScene>
        <Kokedama
          health={health}
          stage={view.stage}
          color={view.color}
          accessories={attached}
          flower={view.flower ?? undefined}
          sleeping={sleeping}
          rocking={care || watering ? undefined : motion}
          care={care ?? (watering ? 'dip' : undefined)}
          fit="xMidYMax meet"
          label={sleeping ? tr('잠자는 중') : describe(view.stage, view.color, attached, view.flower ?? undefined)}
        />
      </MossScene>
      <button
        type="button"
        className="absolute inset-0 cursor-pointer rounded-xl focus-visible:outline-2 focus-visible:-outline-offset-4 focus-visible:outline-[#49352d]"
        onClick={() => {
          onTap?.()
          setTaps(count => count + 1)
        }}
      >
        <span className="absolute left-1/2 -translate-x-1/2 bottom-1 whitespace-nowrap rounded-full bg-[#fffaf0] px-3 py-0.5 text-xs font-bold text-[#49352d] shadow-sm">
          {hint}
        </span>
        {!care && taps > 0 && (
          <span key={taps} aria-hidden="true" className="kokedama-reaction absolute top-[28%] right-[18%] text-3xl text-[#cf4663]">
            {rocks === 0 ? '☀' : rocks % 2 ? '♥' : '♫'}
          </span>
        )}
      </button>
      <figcaption className="pointer-events-none absolute top-2.5 left-2.5 max-w-[calc(100%-1.25rem)] px-3 py-1 rounded-2xl text-balance bg-[#fffaf0] text-[0.8125rem] font-bold text-[#49352d]">
        {title ?? tr('{0}월의 이끼풀', Number(view.month.slice(5)))}&nbsp;· <span className="inline-block">{sleeping ? tr('잠자는 중') : tr(STAGE_NAMES[view.stage])}</span>
      </figcaption>
    </>
  )
}
