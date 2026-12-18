import { tr } from './i18n'
import { useNetworkStatus } from './useNetworkStatus'
import './NetworkBanner.css'

function message(online: boolean, unresponsive: boolean, slow: boolean) {
  if (!online) {
    return {
      kind: 'offline',
      icon: 'wifi_off',
      text: tr('오프라인 상태예요. 연결이 돌아오면 저장과 불러오기를 다시 할 수 있어요.'),
    }
  }
  if (unresponsive) {
    return {
      kind: 'unresponsive',
      icon: 'sync_problem',
      text: tr('서버가 응답하지 않았어요. 저장한 내용이 있는지 잠시 뒤 확인해 주세요.'),
    }
  }
  if (slow) {
    return {
      kind: 'slow',
      icon: 'hourglass_top',
      text: tr('네트워크가 느려요. 응답을 기다리고 있어요.'),
    }
  }
  return null
}

export function NetworkBanner() {
  const state = useNetworkStatus()
  const current = message(state.online, state.unresponsive, state.slow)
  if (current === null) return null
  return (
    <div
      className={`network-banner network-banner-${current.kind}`}
      role="status"
      aria-live="polite"
      aria-atomic="true"
      data-network-banner={current.kind}
      data-network-state={current.kind}
    >
      <span className="material-symbols-outlined" aria-hidden="true">{current.icon}</span>
      <span>{current.text}</span>
    </div>
  )
}
