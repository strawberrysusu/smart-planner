import { useState, useSyncExternalStore } from 'react'
import { tr } from './i18n'
import { acceptPwaUpdate, getPwaUpdateState, subscribePwaUpdate } from './pwa'
import { canLeavePage } from './leaveGuard'

declare const __PLANNER_BUILD__: string

export function ManualUpdate() {
  const current = typeof __PLANNER_BUILD__ === 'string' ? __PLANNER_BUILD__ : ''
  const { updateAvailable } = useSyncExternalStore(subscribePwaUpdate, getPwaUpdateState, getPwaUpdateState)
  const [busy, setBusy] = useState(false)
  const [reload, setReload] = useState(false)
  const [message, setMessage] = useState('')
  async function check() {
    if (busy) return
    setBusy(true)
    setMessage('')
    try {
      if (navigator.onLine === false) throw Error()
      if (updateAvailable || reload) {
        if (await canLeavePage() && !acceptPwaUpdate()) window.location.reload()
        return
      }
      const reg = await navigator.serviceWorker?.getRegistration()
      if (reg) {
        await reg.update()
        if (reg.waiting || getPwaUpdateState().updateAvailable) return
        if (reg.installing) {
          setMessage(tr('새 버전을 준비하고 있어요.'))
          return
        }
      }
      const response = await fetch('/version.json', { cache: 'no-store', signal: AbortSignal.timeout(10000) })
      if (!response.ok || !current) throw Error()
      const version = await response.json()
      if (!version.short || !Number.isSafeInteger(version.run)) throw Error()
      if (current === version.short + ' · ' + version.run) setMessage(tr('최신 버전입니다.'))
      else {
        setReload(true)
        setMessage(tr('새 버전이 준비됐어요.'))
      }
    } catch {
      setMessage(tr('버전을 확인하지 못했어요. 연결을 확인하고 다시 시도해 주세요.'))
    } finally { setBusy(false) }
  }
  return <div className="flex flex-col items-end gap-1 text-sm">
    {current && <span>{current}</span>}
    <button type="button" disabled={busy} onClick={() => void check()}
      className="min-h-11 rounded-full bg-light-on-surface px-4 text-light-surface dark:bg-dark-on-surface dark:text-dark-surface">
      {busy ? tr('처리 중…') : updateAvailable || reload ? tr('지금 업데이트') : tr('업데이트 확인')}
    </button>
    <span role="status">{message}</span>
  </div>
}
