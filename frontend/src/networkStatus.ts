export type NetworkState = {
  online: boolean
  slow: boolean
  unresponsive: boolean
}

export const SLOW_REQUEST_MS = 5_000

type RequestEnd = {
  responded: () => void
  failed: () => void
  end: () => void
}

type NetworkEventTarget = {
  addEventListener(type: string, listener: () => void): unknown
  removeEventListener(type: string, listener: () => void): unknown
  navigator?: { onLine?: boolean }
}

function navigatorOnline(): boolean {
  try {
    const nav = (globalThis as { navigator?: { onLine?: boolean } }).navigator
    return !(nav !== undefined && nav.onLine === false)
  } catch {
    return true
  }
}

const state = {
  online: navigatorOnline(),
  slowRequests: 0,
  unresponsive: false,
}

function snapshot(): NetworkState {
  return {
    online: state.online && navigatorOnline(),
    slow: state.slowRequests > 0,
    unresponsive: state.unresponsive,
  }
}

let current = snapshot()
const listeners = new Set<() => void>()

function notify() {
  const next = snapshot()
  if (next.online === current.online && next.slow === current.slow
    && next.unresponsive === current.unresponsive) {
    return
  }
  current = next
  listeners.forEach(listener => listener())
}

function setOnline(online: boolean) {
  state.online = online
  if (online) state.unresponsive = false
  notify()
}

export function installNetworkListeners(target?: NetworkEventTarget): () => void {
  const win = target ?? (globalThis as { window?: NetworkEventTarget }).window
  if (win === undefined) return () => {}
  const entries = installations.get(win) ?? install(win)
  entries.refs += 1
  let released = false
  return () => {
    if (released) return
    released = true
    const currentEntry = installations.get(win)
    if (currentEntry === undefined) return
    currentEntry.refs -= 1
    if (currentEntry.refs > 0) return
    win.removeEventListener('online', currentEntry.onOnline)
    win.removeEventListener('offline', currentEntry.onOffline)
    installations.delete(win)
  }
}

type Installation = {
  refs: number
  onOnline: () => void
  onOffline: () => void
}

const installations = new Map<NetworkEventTarget, Installation>()

function install(win: NetworkEventTarget): Installation {
  const onOnline = () => setOnline(true)
  const onOffline = () => setOnline(false)
  win.addEventListener('online', onOnline)
  win.addEventListener('offline', onOffline)
  state.online = win.navigator?.onLine !== false
  notify()
  const entry = { refs: 0, onOnline, onOffline }
  installations.set(win, entry)
  return entry
}

export function subscribeNetworkStatus(listener: () => void) {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

export function getNetworkState(): NetworkState {
  return current
}

export function isOnline() {
  return snapshot().online
}

/**
 * Tracks a request until it finishes so the UI can show a slow-network
 * banner before the full timeout, and remembers a timeout/connection failure
 * until the server answers again.
 */
export function beginNetworkRequest(slowAfterMs = SLOW_REQUEST_MS): RequestEnd {
  let ended = false
  let markedSlow = false
  const delay = Number.isFinite(slowAfterMs) ? Math.max(1, slowAfterMs) : SLOW_REQUEST_MS
  const timer = setTimeout(() => {
    if (ended) return
    markedSlow = true
    state.slowRequests += 1
    notify()
  }, delay)
  return {
    responded() {
      state.unresponsive = false
      notify()
    },
    failed() {
      state.unresponsive = true
      notify()
    },
    end() {
      if (ended) return
      ended = true
      clearTimeout(timer)
      if (!markedSlow) return
      markedSlow = false
      state.slowRequests = Math.max(0, state.slowRequests - 1)
      notify()
    },
  }
}

export function resetNetworkStatusForTest() {
  state.online = navigatorOnline()
  state.slowRequests = 0
  state.unresponsive = false
  current = snapshot()
  listeners.forEach(listener => listener())
}
