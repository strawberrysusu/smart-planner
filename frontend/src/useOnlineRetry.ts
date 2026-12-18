import { useEffect, useRef, useState } from 'react'
import { useNetworkStatus } from './useNetworkStatus'

// 연결이 끊겼다가 돌아오면 서버 자료를 다시 불러오도록 증가하는 값이에요.
export function useOnlineRetry() {
  const network = useNetworkStatus()
  const [retryKey, setRetryKey] = useState(0)
  const wasOnline = useRef(network.online)
  useEffect(() => {
    if (network.online && !wasOnline.current) setRetryKey(n => n + 1)
    wasOnline.current = network.online
  }, [network.online])
  return retryKey
}
