// 위쪽 스푼 팝업 안에 넣는 내 이끼풀. 팝업을 열 때 이번 달 이끼풀을 읽어 그리고, 그 밑에 이끼풀·상점·진열장으로 가는 버튼을 둬요.
import { useEffect, useState } from 'react'
import './SpoonPopupKokedama.css'
import { api } from './api'
import { tr } from './i18n'
import { healthLabel, type KokedamaHealth } from './kokedamaHealth'
import Kokedama from './Kokedama'
import MossScene from './MossScene'
import { STAGE_NAMES, describe } from './kokedamaNames'
import { ShelfPicture } from './ui/components/ShelfPicture'
import { StorePicture } from './ui/components/StorePicture'
import type { KokedamaView } from './types'
import { MossPicture } from './ui/components/MossPicture'

type Props = {
  health?: KokedamaHealth
  onOpen: (panel: 'kokedama' | 'shop' | 'showcase') => void
  // 설정의 라벨 관리(라벨마다 완료 보상 이슬 수를 정하는 곳)로 가요
  onOpenRewardSettings: () => void
}

export default function SpoonPopupKokedama({ health, onOpen, onOpenRewardSettings }: Props) {
  const [view, setView] = useState<KokedamaView | null>(null)
  // 팝업에서 깨워도 이번 달 물 주기 기록은 바뀌지 않는다.
  const [taps, setTaps] = useState(0)
  useEffect(() => {
    let cancelled = false
    void api<KokedamaView>('GET', '/api/kokedama').then((result) => {
      if (!cancelled && result.ok) setView(result.data)
    })
    return () => { cancelled = true }
  }, [])

  const attached = view?.accessories.filter((each) => each.attached).map((each) => each.item) ?? []
  const rocks = taps - (view?.waterUsed === 0 ? 1 : 0)
  const sleeping = rocks < 0
  const motion = sleeping ? undefined : rocks > 0 ? rocks : taps ? 'wake' : 'idle'
  const hint = sleeping ? tr('눌러서 깨우기') : tr('눌러서 흔들기')
  const button = 'flex-1 inline-flex items-center justify-center gap-1.5 h-10 rounded-full border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high font-label text-label-md text-light-on-surface dark:text-dark-on-surface whitespace-nowrap'
  return (
    <div className="spoon-popup-kokedama flex flex-col items-center gap-2 p-3 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/70 dark:border-dark-outline-variant/70">
      <figure className="relative m-0 w-full aspect-[1/0.95] overflow-hidden rounded-xl border-2 border-[#49352d] [&>svg]:block [&>svg]:w-full [&>svg]:h-full">
        <MossScene>
          {view !== null && (
            <Kokedama
              health={health}
              stage={view.stage}
              color={view.color}
              accessories={attached}
              flower={view.flower ?? undefined}
              sleeping={sleeping}
              rocking={motion}
              fit="xMidYMax meet"
              label={sleeping ? tr('아직 물을 주지 않아 잠든 이끼풀') : describe(view.stage, view.color, attached, view.flower ?? undefined)}
            />
          )}
        </MossScene>
        {view !== null && (
          <button
            type="button"
            className="absolute inset-0 cursor-pointer rounded-xl focus-visible:outline-2 focus-visible:-outline-offset-4 focus-visible:outline-[#49352d]"
            onClick={() => setTaps(count => count + 1)}
          >
            <span className="absolute left-1/2 -translate-x-1/2 bottom-1 whitespace-nowrap rounded-full bg-[#fffaf0] px-3 py-0.5 text-xs font-bold text-[#49352d] shadow-sm">
              {hint}
            </span>
            {taps > 0 && (
              <span key={taps} aria-hidden="true" className="kokedama-reaction absolute top-[28%] right-[18%] text-3xl text-[#cf4663]">
                {rocks === 0 ? '☀' : rocks % 2 ? '♥' : '♫'}
              </span>
            )}
          </button>
        )}
        {view !== null && (
          <figcaption className="pointer-events-none absolute top-2.5 left-2.5 px-3 py-1 rounded-full bg-[#fffaf0] text-[0.8125rem] font-bold text-[#49352d]">
            {tr('{0}월의 이끼풀', Number(view.month.slice(5)))} · {sleeping ? tr('잠자는 중') : tr(STAGE_NAMES[view.stage])}
          </figcaption>
        )}
      </figure>
      {view && health && <span className="text-center text-xs font-semibold">{healthLabel(health)}</span>}
      <div className="flex w-full gap-2">
        <button type="button" className={button} onClick={() => onOpen('kokedama')}>
          <MossPicture className="size-6 shrink-0" />{tr('이끼풀')}
        </button>
        <button type="button" className={button} onClick={() => onOpen('shop')}>
          <StorePicture className="size-6 shrink-0" />{tr('상점')}
        </button>
        <button type="button" className={button} onClick={() => onOpen('showcase')}>
          <ShelfPicture className="size-6 shrink-0" />{tr('진열장')}
        </button>
      </div>
      <div className="flex w-full flex-col items-center gap-1.5 pt-1">
        <p className="m-0 text-center font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
          {tr('일정을 완료하고 이슬을 얻어요.')}
        </p>
        <button
          type="button"
          onClick={onOpenRewardSettings}
          className="inline-flex items-center gap-1 px-3 py-1.5 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover active:scale-[0.97] whitespace-nowrap shrink-0"
        >
          <span className="material-symbols-outlined text-[14px]" aria-hidden="true">local_florist</span>
          {tr('목표 이슬 변경')}
        </button>
      </div>
    </div>
  )
}
