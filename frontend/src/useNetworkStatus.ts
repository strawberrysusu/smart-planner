import { useEffect, useSyncExternalStore } from 'react'
import { getNetworkState, installNetworkListeners, subscribeNetworkStatus } from './networkStatus.ts'

export function useNetworkStatus() {
  useEffect(() => installNetworkListeners(), [])
  return useSyncExternalStore(subscribeNetworkStatus, getNetworkState, getNetworkState)
}
