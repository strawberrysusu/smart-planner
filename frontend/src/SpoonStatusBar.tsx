import { useState } from 'react'
import { api } from './api'
import { tr } from './i18n'
import type { SpoonStatus } from './types'
import { DropPicture } from './ui/components/DropPicture'
import { SproutPicture, TargetPicture } from './ui/components/GrowthPictures'

export default function SpoonStatusBar({ status, onChange }: {
  status: SpoonStatus
  onChange?: (next: SpoonStatus) => void
}) {
  const { growth } = status
  const [target, setTarget] = useState(growth.target)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  async function save() {
    setBusy(true)
    const result = await api<SpoonStatus>('POST', '/api/spoons/target', { target })
    setBusy(false)
    if (result.ok && result.data) onChange?.(result.data)
    else setError(result.message)
  }
  return (
    <section className="flex w-full flex-col gap-2 text-xs tabular-nums">
      <div className="flex flex-wrap items-center justify-between gap-1 font-semibold">
        <span className="inline-flex items-center gap-1"><SproutPicture />{tr('새싹 {0}', growth.sprouts)}</span>
        <span className="inline-flex items-center gap-1"><DropPicture className="size-5" />{tr('{0} 이슬', status.unlimited ? '∞' : status.balance)}</span>
      </div>
      <span>{tr('연속 {0}일 · 이번 주 {1}/5일 · 이번 달 {2}/20일', growth.streak, Math.min(5, growth.weekDays), Math.min(20, growth.monthDays))}</span>
      {growth.pendingTarget && <strong>{tr('{0}부터 목표 {1}점', growth.activatesOn, growth.pendingTarget)}</strong>}
      {growth.editableOn ? <span>{tr('{0}부터 다시 변경할 수 있어요.', growth.editableOn)}</span> : onChange && (
        <form className="flex flex-col gap-1" onSubmit={e => { e.preventDefault(); void save() }}>
          <label className="flex items-center gap-2">
            <TargetPicture />{tr('하루 활동 목표')} <strong>{target}</strong>
            <input className="min-w-0 flex-1 accent-light-primary dark:accent-dark-primary" type="range" min="1" max="100" value={target}
              disabled={busy} onChange={e => setTarget(Number(e.target.value))} />
          </label>
          {target !== growth.target && <button className="btn-primary" disabled={busy}>{tr('내일부터 적용 · 7일간 고정')}</button>}
          {error && <span role="alert">{error}</span>}
        </form>
      )}
    </section>
  )
}
