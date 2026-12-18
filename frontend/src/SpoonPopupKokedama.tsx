// 위쪽 스푼 팝업 안에 넣는 내 이끼풀. 팝업을 열 때 이번 달 이끼풀을 읽어 그리고, 그 밑에 이끼풀과 상점으로 가는 버튼을 둬요.
import { useEffect, useState } from 'react'
import { api } from './api'
import { tr } from './i18n'
import Kokedama from './Kokedama'
import MossScene from './MossScene'
import { STAGE_NAMES, describe } from './kokedamaNames'
import { StorePicture } from './ui/components/StorePicture'
import type { KokedamaView } from './types'
import { MossPicture } from './ui/components/MossPicture'

type Props = {
  onOpen: (panel: 'kokedama' | 'shop') => void
}

export default function SpoonPopupKokedama({ onOpen }: Props) {
  const [view, setView] = useState<KokedamaView | null>(null)
  useEffect(() => {
    let cancelled = false
    void api<KokedamaView>('GET', '/api/kokedama').then((result) => {
      if (!cancelled && result.ok) setView(result.data)
    })
    return () => { cancelled = true }
  }, [])

  const attached = view?.accessories.filter((each) => each.attached).map((each) => each.item) ?? []
  const sleeping = view?.waterUsed === 0
  const button = 'flex-1 inline-flex items-center justify-center gap-1.5 h-10 rounded-full border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high font-label text-label-md text-light-on-surface dark:text-dark-on-surface'
  return (
    <div className="spoon-popup-kokedama flex flex-col items-center gap-2 p-3 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/70 dark:border-dark-outline-variant/70">
      <figure className="relative m-0 w-full aspect-[1/0.95] overflow-hidden rounded-xl border-2 border-[#49352d] [&>svg]:block [&>svg]:w-full [&>svg]:h-full">
        <MossScene>
          {view !== null && (
            <Kokedama
              stage={view.stage}
              color={view.color}
              accessories={attached}
              flower={view.flower ?? undefined}
              sleeping={sleeping}
              fit="xMidYMax meet"
              label={sleeping ? tr('아직 물을 주지 않아 잠든 이끼풀') : describe(view.stage, view.color, attached, view.flower ?? undefined)}
            />
          )}
        </MossScene>
        {view !== null && (
          <figcaption className="absolute top-2.5 left-2.5 px-3 py-1 rounded-full bg-[#fffaf0] text-[0.8125rem] font-bold text-[#49352d]">
            {tr('{0}월의 이끼풀', Number(view.month.slice(5)))} · {sleeping ? tr('잠자는 중') : tr(STAGE_NAMES[view.stage])}
          </figcaption>
        )}
      </figure>
      <div className="flex w-full gap-2">
        <button type="button" className={button} onClick={() => onOpen('kokedama')}>
          <MossPicture className="size-6 shrink-0" />{tr('이끼풀 보러 가기')}
        </button>
        <button type="button" className={button} onClick={() => onOpen('shop')}>
          <StorePicture className="size-6 shrink-0" />{tr('상점 가기')}
        </button>
      </div>
    </div>
  )
}
