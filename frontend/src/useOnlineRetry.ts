import { useEffect, useRef, useState } from 'react'
import { useNetworkStatus } from './useNetworkStatus'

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
