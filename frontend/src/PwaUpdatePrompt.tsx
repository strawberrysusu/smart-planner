import { useSyncExternalStore } from 'react'
import { tr } from './i18n'
import { acceptPwaUpdate, getPwaUpdateState, subscribePwaUpdate } from './pwa'
import './PwaUpdatePrompt.css'

export function PwaUpdatePrompt() {
  const { updateAvailable } = useSyncExternalStore(subscribePwaUpdate, getPwaUpdateState, getPwaUpdateState)
  if (!updateAvailable) return null
  return (
    <div className="pwa-update-prompt" role="status" aria-live="polite" data-pwa-update>
      <span>{tr('새 버전이 준비됐어요.')}</span>
      <button type="button" onClick={() => acceptPwaUpdate()}>
        {tr('지금 업데이트')}
      </button>
    </div>
  )
}
