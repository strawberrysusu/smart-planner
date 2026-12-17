export type DiagnosticSource = 'render' | 'unhandledrejection' | 'error'

export type ErrorDiagnostic = {
  id: string
  at: string
  source: DiagnosticSource
  scope: string | null
  message: string
  stack: string | null
  componentStack: string | null
  path: string | null
}

type Store = Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>

export const DIAGNOSTICS_STORAGE_KEY = 'smart-planner:error-diagnostics:v1'
const LIMIT = 20
const MAX_TEXT = 2_000

let memory: ErrorDiagnostic[] = []

function browserStore(): Store | null {
  try {
    if (typeof sessionStorage !== 'undefined') return sessionStorage
    const win = (globalThis as { window?: Window }).window
    return win?.sessionStorage ?? null
  } catch {
    return null
  }
}

function text(value: unknown, fallback: string) {
  if (typeof value !== 'string' || value.trim() === '') return fallback
  return value.length > MAX_TEXT ? `${value.slice(0, MAX_TEXT)}…` : value
}

function reasonMessage(reason: unknown) {
  if (reason === null || reason === undefined) return 'Unknown error'
  if (reason instanceof Error) return text(reason.message, reason.name || 'Error')
  if (typeof reason === 'string') return text(reason, 'Unknown error')
  if (reason !== null && typeof reason === 'object') {
    const candidate = reason as { message?: unknown; name?: unknown }
    if (typeof candidate.message === 'string') return text(candidate.message, 'Unknown error')
    if (typeof candidate.name === 'string') return text(candidate.name, 'Unknown error')
  }
  try {
    return text(String(reason), 'Unknown error')
  } catch {
    return 'Unknown error'
  }
}

function reasonStack(reason: unknown) {
  if (reason !== null && typeof reason === 'object') {
    const candidate = reason as { stack?: unknown }
    if (typeof candidate.stack === 'string') return text(candidate.stack, '')
  }
  return null
}

function currentPath(target: Window | null = typeof window === 'undefined' ? null : window) {
  try {
    return target?.location?.pathname || null
  } catch {
    return null
  }
}

function readStored(store: Store | null): ErrorDiagnostic[] {
  if (store === null) return []
  try {
    const raw = store.getItem(DIAGNOSTICS_STORAGE_KEY)
    if (raw === null) return []
    const parsed: unknown = JSON.parse(raw)
    if (!Array.isArray(parsed)) return []
    return parsed.filter((entry): entry is ErrorDiagnostic => {
      if (entry === null || typeof entry !== 'object') return false
      const value = entry as Partial<ErrorDiagnostic>
      return typeof value.at === 'string' && typeof value.message === 'string'
        && typeof value.source === 'string'
    }).slice(0, LIMIT)
  } catch {
    return []
  }
}

function writeStored(store: Store | null, entries: ErrorDiagnostic[]) {
  if (store === null) return
  try {
    store.setItem(DIAGNOSTICS_STORAGE_KEY, JSON.stringify(entries))
  } catch {
    // A full or blocked storage must not hide the original error.
  }
}

export function readErrorDiagnostics(store: Store | null = browserStore()): ErrorDiagnostic[] {
  const saved = readStored(store)
  return saved.length > 0 ? saved : [...memory]
}

export function clearErrorDiagnostics(store: Store | null = browserStore()) {
  memory = []
  if (store === null) return
  try {
    store.removeItem(DIAGNOSTICS_STORAGE_KEY)
  } catch {
  }
}

export function recordErrorDiagnostic(input: {
  source: DiagnosticSource
  scope?: string | null
  message?: unknown
  error?: unknown
  stack?: unknown
  componentStack?: unknown
  path?: string | null
}): ErrorDiagnostic {
  const reason = input.error
  const entry: ErrorDiagnostic = {
    id: `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`,
    at: new Date().toISOString(),
    source: input.source,
    scope: input.scope ?? null,
    message: input.message === undefined ? reasonMessage(reason) : text(input.message, 'Unknown error'),
    stack: input.stack === undefined ? reasonStack(reason) : text(input.stack, '') || null,
    componentStack: typeof input.componentStack === 'string' ? text(input.componentStack, '') : null,
    path: input.path === undefined ? currentPath() : input.path,
  }
  const store = browserStore()
  const next = [entry, ...readErrorDiagnostics(store)].slice(0, LIMIT)
  memory = next
  writeStored(store, next)
  try {
    console.error(`[planner:${entry.source}]${entry.scope ? ` ${entry.scope}` : ''}`, entry.message)
  } catch {
  }
  return entry
}

const cleanups = new WeakMap<EventTarget, () => void>()

export function installErrorDiagnostics(
  target: Window | undefined = typeof window === 'undefined' ? undefined : window,
): () => void {
  if (target === undefined) return () => {}
  const existing = cleanups.get(target)
  if (existing !== undefined) return existing

  const onRejection = (event: Event) => {
    const reason = (event as PromiseRejectionEvent).reason
    recordErrorDiagnostic({
      source: 'unhandledrejection',
      error: reason,
      path: currentPath(target),
    })
  }
  const onError = (event: Event) => {
    const errorEvent = event as ErrorEvent
    if (!errorEvent.error && !errorEvent.message) return
    recordErrorDiagnostic({
      source: 'error',
      error: errorEvent.error,
      message: errorEvent.error ? undefined : errorEvent.message,
      path: currentPath(target),
    })
  }

  target.addEventListener('unhandledrejection', onRejection)
  target.addEventListener('error', onError)
  const cleanup = () => {
    target.removeEventListener('unhandledrejection', onRejection)
    target.removeEventListener('error', onError)
    cleanups.delete(target)
  }
  cleanups.set(target, cleanup)
  return cleanup
}
