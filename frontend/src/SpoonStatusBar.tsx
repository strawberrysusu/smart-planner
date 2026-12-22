import { useState } from 'react'
import { api } from './api'
import { tr } from './i18n'
import type { SpoonStatus } from './types'
import { DropPicture } from './ui/components/DropPicture'

const modes = { LIGHT: '가볍게', STEADY: '꾸준히', FULL: '충실히' } as const
const dates = { TOMORROW: '내일', NEXT_WEEK: '다음 주' } as const

export default function SpoonStatusBar({ status, onChange }: {
  status: SpoonStatus
  onChange?: (next: SpoonStatus) => void
}) {
  const { growth } = status
  const [when, setWhen] = useState<keyof typeof dates>('TOMORROW')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  async function save(mode: string) {
    setBusy(true)
    const result = await api<SpoonStatus>('POST', '/api/spoons/target', { mode, when })
    setBusy(false)
    if (result.ok && result.data) onChange?.(result.data)
    else setError(result.message)
  }
  return (
    <section className="flex w-full flex-col gap-2 text-xs tabular-nums">
      <strong className="inline-flex items-center gap-1"><DropPicture className="size-5 shrink-0" />{tr('새싹 {0}', growth.sprouts)}</strong>
      {onChange && <details className="rounded-xl border border-light-outline-variant p-3 dark:border-dark-outline-variant">
        <summary className="cursor-pointer font-semibold">{tr('내일 · 다음 주 계획')}</summary>
        {growth.pendingMode ? <p role="status">{tr('{0}부터 {1}', growth.activatesOn, tr(modes[growth.pendingMode]))}</p> : <>
          <div className="my-2 flex gap-1">
            {(Object.keys(dates) as (keyof typeof dates)[]).map(date =>
              <button key={date} disabled={busy} aria-pressed={when === date} onClick={() => setWhen(date)}
                className="flex-1 rounded-full py-2 aria-pressed:bg-light-primary aria-pressed:text-light-on-primary dark:aria-pressed:bg-dark-primary dark:aria-pressed:text-dark-on-primary">{tr(dates[date])}</button>)}
          </div>
          {Object.entries(modes).map(([mode, label]) =>
            <button key={mode} disabled={busy || growth.mode === mode} onClick={() => void save(mode)}
              className="flex w-full items-center justify-between gap-1 rounded-lg p-2 hover:bg-light-surface-container-high disabled:opacity-60 dark:hover:bg-dark-surface-container-high">
              <strong>{tr(label)}{growth.mode === mode && <span className="ml-1 font-normal">({tr('현재 페이스')})</span>}</strong>
              <span>{when === 'TOMORROW' ? tr('내일부터') : tr('월요일부터')}</span>
            </button>)}
          {error && <span role="alert">{error}</span>}
        </>}
      </details>}
    </section>
  )
}
