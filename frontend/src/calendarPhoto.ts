import { createContext, useContext, useSyncExternalStore } from 'react'

function access(name: string, value?: Uint8Array | null) {
  return new Promise<unknown>((resolve, reject) => {
    const open = indexedDB.open(name, 1)
    open.onupgradeneeded = () => open.result.createObjectStore('calendar')
    open.onerror = () => reject(open.error)
    open.onsuccess = () => {
      const db = open.result
      try {
        const tx = db.transaction('calendar', value === undefined ? 'readonly' : 'readwrite')
        const store = tx.objectStore('calendar')
        const read = value === undefined ? store.get('photo') : null
        if (value === null) store.delete('photo')
        else if (value !== undefined) store.put(value, 'photo')
        tx.onabort = () => reject(tx.error)
        tx.oncomplete = () => resolve(read?.result)
      } catch (error) { reject(error) } finally { db.close() }
    }
  })
}

function photoCache<T>(name: string, encode: (value: T) => Promise<Uint8Array>, decode: (saved: Uint8Array) => Promise<T>) {
  let photo: T | null = null
  let loading: Promise<void> | undefined
  const listeners = new Set<() => void>()
  function publish(value: T | null) {
    photo = value
    listeners.forEach(notify => notify())
  }
  async function load() {
    const saved = await access(name)
    if (saved === undefined) return
    if (!(saved instanceof Uint8Array)) throw new Error('Invalid background')
    publish(await decode(saved))
  }
  function subscribe(notify: () => void) {
    loading ??= load()
    void loading.catch(() => {})
    listeners.add(notify)
    return () => { listeners.delete(notify) }
  }
  async function savePhoto(value: T | null) {
    if (loading) await loading
    await access(name, value === null ? null : await encode(value))
    publish(value)
  }
  return { currentPhoto: () => photo, savePhoto, subscribe }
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
