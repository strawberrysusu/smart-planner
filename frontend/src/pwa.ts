export type PwaUpdateState = {
  updateAvailable: boolean
}

type UpdateListener = () => void

export type ServiceWorkerLike = {
  state?: string
  postMessage(message: unknown): void
  addEventListener(type: string, listener: () => void): void
  removeEventListener(type: string, listener: () => void): void
}

export type ServiceWorkerRegistrationLike = {
  waiting: ServiceWorkerLike | null
  installing: ServiceWorkerLike | null
  update(): Promise<unknown>
  addEventListener(type: string, listener: () => void): void
  removeEventListener(type: string, listener: () => void): void
}

export type ServiceWorkerContainerLike = {
  controller: unknown
  register(url: string, options?: { scope?: string }): Promise<ServiceWorkerRegistrationLike | undefined>
  addEventListener(type: string, listener: () => void): void
  removeEventListener(type: string, listener: () => void): void
}

type PwaEnvironment = {
  navigator?: { serviceWorker?: ServiceWorkerContainerLike }
  window?: {
    location: { reload(): void }
    addEventListener(type: string, listener: () => void): void
    removeEventListener(type: string, listener: () => void): void
  }
  document?: {
    visibilityState: string
    addEventListener(type: string, listener: () => void): void
    removeEventListener(type: string, listener: () => void): void
  }
}

let registration: ServiceWorkerRegistrationLike | null = null
let waitingWorker: ServiceWorkerLike | null = null
let listening = false
let reloadWhenActivated = false
let state: PwaUpdateState = { updateAvailable: false }
const listeners = new Set<UpdateListener>()

function publish(updateAvailable: boolean) {
  if (state.updateAvailable === updateAvailable) return
  state = { updateAvailable }
  listeners.forEach(listener => listener())
}

export function subscribePwaUpdate(listener: UpdateListener) {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

export function getPwaUpdateState(): PwaUpdateState {
  return state
}

export function acceptPwaUpdate() {
  const worker = waitingWorker ?? registration?.waiting ?? null
  if (worker === null) return false
  reloadWhenActivated = true
  worker.postMessage({ type: 'SKIP_WAITING' })
  return true
}

function trackInstalling(
  reg: ServiceWorkerRegistrationLike,
  worker: ServiceWorkerLike,
  container: ServiceWorkerContainerLike,
  tracked: WeakSet<ServiceWorkerLike>,
  offer: (worker: ServiceWorkerLike) => void,
) {
  if (tracked.has(worker)) return
  tracked.add(worker)
  worker.addEventListener('statechange', () => {
    if (worker.state === 'installed' && container.controller !== null) {
      offer(reg.waiting ?? worker)
    }
  })
}

export function registerServiceWorker(
  container: ServiceWorkerContainerLike | undefined = (globalThis as PwaEnvironment).navigator?.serviceWorker,
  reload: () => void = () => (globalThis as PwaEnvironment).window?.location.reload(),
) {
  const env = globalThis as PwaEnvironment
  if (!container || !env.window || listening) return () => {}
  listening = true
  let stopped = false
  const tracked = new WeakSet<ServiceWorkerLike>()
  const cleanups: (() => void)[] = []

  const offer = (worker: ServiceWorkerLike | null) => {
    if (stopped || worker === null) return
    waitingWorker = worker
    publish(true)
  }

  const onControllerChange = () => {
    if (stopped || !reloadWhenActivated) return
    reloadWhenActivated = false
    waitingWorker = null
    publish(false)
    reload()
  }
  container.addEventListener('controllerchange', onControllerChange)
  cleanups.push(() => container.removeEventListener('controllerchange', onControllerChange))

  const checkForUpdate = () => {
    if (stopped || (env.document !== undefined && env.document.visibilityState !== 'visible')) return
    if (registration === null) return
    void registration.update().catch(() => {})
  }
  env.document?.addEventListener('visibilitychange', checkForUpdate)
  env.window.addEventListener('online', checkForUpdate)
  if (env.document) cleanups.push(() => env.document?.removeEventListener('visibilitychange', checkForUpdate))
  cleanups.push(() => env.window?.removeEventListener('online', checkForUpdate))

  void container.register('/sw.js', { scope: '/' }).then((reg) => {
    if (stopped || !reg) return
    registration = reg
    if (reg.waiting && container.controller !== null) offer(reg.waiting)
    if (reg.installing) trackInstalling(reg, reg.installing, container, tracked, offer)
    const onUpdateFound = () => {
      if (reg.installing) trackInstalling(reg, reg.installing, container, tracked, offer)
    }
    reg.addEventListener('updatefound', onUpdateFound)
    cleanups.push(() => reg.removeEventListener('updatefound', onUpdateFound))
  }).catch(() => {
    // Registration failure should not break the app; the browser simply stays online-only.
  })

  return () => {
    stopped = true
    listening = false
    cleanups.splice(0).forEach(cleanup => cleanup())
    registration = null
    waitingWorker = null
    reloadWhenActivated = false
    publish(false)
  }
}

export function resetPwaForTest() {
  registration = null
  waitingWorker = null
  listening = false
  reloadWhenActivated = false
  state = { updateAvailable: false }
  listeners.clear()
}
