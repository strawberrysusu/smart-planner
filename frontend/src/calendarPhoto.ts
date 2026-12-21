import { createContext, useContext, useSyncExternalStore } from 'react'

type Frame = { zoom: number; x: number; y: number; fit?: 'cover' | 'contain' }
export const defaultFrame: Frame = { zoom: 100, x: 50, y: 50 }

function access(name: string, value?: Uint8Array | Frame | null, key = 'photo') {
  return new Promise<{ photo: unknown; frame?: Frame }>((resolve, reject) => {
    const open = indexedDB.open(name, 1)
    open.onupgradeneeded = () => open.result.createObjectStore('calendar')
    open.onerror = () => reject(open.error)
    open.onsuccess = () => {
      const db = open.result
      try {
        const tx = db.transaction('calendar', value === undefined ? 'readonly' : 'readwrite')
        const store = tx.objectStore('calendar')
        const read = value === undefined ? store.get('photo') : null
        const frame = value === undefined ? store.get('frame') : null
        if (value === null) {
          store.delete('frame')
          store.delete('photo')
        } else if (value !== undefined) store.put(value, key)
        tx.onabort = () => reject(tx.error)
        tx.oncomplete = () => resolve({ photo: read?.result, frame: frame?.result })
      } catch (error) { reject(error) } finally { db.close() }
    }
  })
}

function photoCache<T>(name: string, encode: (value: T) => Promise<Uint8Array>, decode: (saved: Uint8Array) => Promise<T>) {
  let photo: T | null = null
  let framing = defaultFrame
  let committed = defaultFrame
  let pending = 0
  let loading: Promise<void> | undefined
  let writes = Promise.resolve()
  const listeners = new Set<() => void>()
  function publish() {
    if (!pending) framing = committed
    listeners.forEach(notify => notify())
  }
  async function load() {
    const { photo: saved, frame } = await access(name)
    if (saved !== undefined) {
      if (!(saved instanceof Uint8Array)) throw new Error('Invalid background')
      photo = await decode(saved)
    }
    if (frame && [frame.zoom, frame.x, frame.y].every(Number.isFinite)) committed = frame
    publish()
  }
  function subscribe(notify: () => void) {
    loading ??= writes.then(load)
    void loading.catch(() => {})
    listeners.add(notify)
    return () => { listeners.delete(notify) }
  }
  function enqueue(write: () => Promise<void>) {
    const next = writes.then(write)
    writes = next.catch(() => {})
    return next
  }
  function savePhoto(value: T | null) {
    const ready = loading
    return enqueue(async () => {
      await ready
      await access(name, value === null ? null : await encode(value))
      photo = value
      if (value === null) committed = defaultFrame
      publish()
    })
  }
  function saveFrame(frame: Frame) {
    loading ??= writes.then(load)
    framing = frame
    pending++
    const saved = enqueue(async () => {
      try {
        await loading
        await access(name, frame, 'frame')
        committed = frame
      } finally {
        pending--
        if (!pending && framing !== committed) publish()
      }
    })
    publish()
    return saved
  }
  return { currentPhoto: () => photo, get framing() { return framing }, savePhoto, saveFrame, subscribe }
}

const bytes = async (value: Uint8Array) => value
export const { currentPhoto, savePhoto } = photoCache('pentask-background', bytes, bytes)

export function photoStore({ name, key }: { name: string; key: CryptoKey }) {
  const additionalData = new TextEncoder().encode(name)
  return photoCache<string>(name, async value => {
    const iv = crypto.getRandomValues(new Uint8Array(12))
    const cipher = await crypto.subtle.encrypt({ name: 'AES-GCM', iv, additionalData }, key, new TextEncoder().encode(value))
    const output = new Uint8Array(12 + cipher.byteLength)
    output.set(iv)
    output.set(new Uint8Array(cipher), 12)
    return output
  }, async saved => {
    const plain = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: saved.slice(0, 12), additionalData }, key, saved.slice(12))
    return new TextDecoder().decode(plain)
  })
}

export const PhotoContext = createContext<ReturnType<typeof photoStore> | null>(null)
const skip = () => () => {}
const empty = () => null
export function usePhoto(active = true) {
  const store = useContext(PhotoContext)
  return useSyncExternalStore(active && store ? store.subscribe : skip, active && store ? store.currentPhoto : empty, empty)
}

const initialFrame = () => defaultFrame
export function usePhotoFrame(active = true) {
  const store = useContext(PhotoContext)
  return useSyncExternalStore(active && store ? store.subscribe : skip, active && store ? () => store.framing : initialFrame, initialFrame)
}
