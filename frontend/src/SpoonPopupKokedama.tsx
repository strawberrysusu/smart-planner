// 위쪽 스푼 팝업 안에 넣는 내 이끼풀. 팝업을 열 때 이번 달 이끼풀을 읽어 그리고, 그 밑에 이끼풀과 상점으로 가는 버튼을 둬요.
import { useEffect, useState } from 'react'
import { api } from './api'
import { tr } from './i18n'
import Kokedama from './Kokedama'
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
      <div className="h-[120px] w-full flex justify-center [&>svg]:h-full [&>svg]:w-auto">
        {view !== null && (
          <Kokedama
            stage={view.stage}
            color={view.color}
            accessories={attached}
            flower={view.flower ?? undefined}
            sleeping={sleeping}
            label={sleeping ? tr('아직 물을 주지 않아 잠든 이끼풀') : describe(view.stage, view.color, attached, view.flower ?? undefined)}
          />
        )}
      </div>
      {view !== null && (
        <p className="font-label text-label-md text-light-on-surface dark:text-dark-on-surface">
          {tr('{0}월의 이끼풀', Number(view.month.slice(5)))} · {sleeping ? tr('잠자는 중') : tr(STAGE_NAMES[view.stage])}
        </p>
      )}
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
