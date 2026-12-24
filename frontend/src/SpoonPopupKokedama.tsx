// 위쪽 스푼 팝업 안에 넣는 내 이끼풀. 팝업을 열 때 이번 달 이끼풀을 읽어 그리고, 그 밑에 이끼풀·상점·진열장으로 가는 버튼을 둬요.
import { useEffect, useState } from 'react'
import InteractiveKokedama from './InteractiveKokedama'
import { api } from './api'
import { tr } from './i18n'
import type { KokedamaHealth } from './kokedamaHealth'
import { ShelfPicture } from './ui/components/ShelfPicture'
import { StorePicture } from './ui/components/StorePicture'
import SpoonStatusBar from './SpoonStatusBar'
import type { SpoonStatus, KokedamaView } from './types'
import { MossPicture } from './ui/components/MossPicture'

type Props = {
  status: SpoonStatus | null
  onChange: (status: SpoonStatus) => void
  health?: KokedamaHealth
  onOpen: (panel: 'kokedama' | 'shop' | 'showcase') => void
  // 설정의 라벨 관리(라벨마다 활동 점수를 정하는 곳)로 가요
  onOpenRewardSettings: () => void
}

export default function SpoonPopupKokedama({ status, onChange, health, onOpen, onOpenRewardSettings }: Props) {
  const [view, setView] = useState<KokedamaView | null>(null)
  useEffect(() => {
    let cancelled = false
    void api<KokedamaView>('GET', '/api/kokedama').then((result) => {
      if (!cancelled && result.ok) setView(result.data)
    })
    return () => { cancelled = true }
  }, [])

  const watered = !!status?.growth?.checkedIn || !!view?.waterUsed
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  async function checkIn() {
    if (busy || watered || !view) return
    setBusy(true)
    setError('')
    const result = await api<KokedamaView>('POST', '/api/kokedama/water', { waterUsed: view.waterUsed })
    setBusy(false)
    if (result.ok && result.data) setView(result.data)
    else setError(result.message)
  }

  const button = 'flex min-w-0 flex-col items-center justify-center gap-1 min-h-16 rounded-2xl border border-light-outline-variant dark:border-dark-outline-variant bg-light-surface-container-lowest dark:bg-dark-surface-container px-1 py-2.5 whitespace-nowrap hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high font-label text-label-md text-light-on-surface dark:text-dark-on-surface text-center leading-tight transition-colors'
  return (
    <div className="spoon-popup-kokedama flex flex-col items-center gap-2 p-3 rounded-md bg-light-surface-container-low dark:bg-dark-surface-container border border-light-outline-variant/70 dark:border-dark-outline-variant/70">
      {status?.growth && <SpoonStatusBar key={status.growth.target} status={status} onChange={onChange} />}
      <p className="m-0 text-xs leading-relaxed">{tr('라벨 일정을 완료하고 가운데에 머물면 자정에 새싹을 가장 많이 받아요.')}</p>
      <figure className="relative m-0 w-full aspect-[1/0.95] overflow-hidden rounded-xl border-2 border-[#49352d] [&>svg]:block [&>svg]:w-full [&>svg]:h-full">
        {view && <InteractiveKokedama key={String(watered)} hydrated={watered} view={view} health={health} />}
      </figure>
      {view && (watered
        ? <span role="status" className="text-xs">{tr('물을 줬어요.')}</span>
        : <button type="button" className="w-full rounded-full py-2 text-xs font-semibold text-light-primary hover:bg-light-primary-soft dark:text-dark-primary dark:hover:bg-dark-primary-soft" disabled={busy} onClick={() => void checkIn()}>
            {tr('체크인하면 무료로 물을 줘요.')}
          </button>)}
      {error && <span role="alert" className="text-xs">{error}</span>}
      <div className="grid w-full grid-cols-3 gap-2">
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
        <button
          type="button"
          onClick={onOpenRewardSettings}
          className="inline-flex items-center gap-1 px-3 py-1.5 rounded-full bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink font-label text-label-sm hover:bg-light-ink-hover dark:hover:bg-dark-ink-hover active:scale-[0.97] whitespace-nowrap shrink-0"
        >
          <span className="material-symbols-outlined text-[14px]" aria-hidden="true">local_florist</span>
          {tr('라벨 점수 변경')}
        </button>
      </div>
    </div>
  )
}
