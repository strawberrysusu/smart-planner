import { useSyncExternalStore } from 'react'

let photo: string | null = null
const listeners = new Set<() => void>()
export const currentPhoto = () => photo

function access(value?: string | null) {
  return new Promise<void>((resolve, reject) => {
    const open = indexedDB.open('pentask-background', 1)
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
        tx.oncomplete = () => {
          photo = read ? read.result ?? null : value ?? null
          listeners.forEach(notify => notify())
          resolve()
        }
      } catch (error) { reject(error) } finally { db.close() }
    }
  })
}
export const savePhoto = (value: string | null) => access(value)
async function load() {
  if (indexedDB.databases && !(await indexedDB.databases()).some(db => db.name === 'pentask-background')) return
  await access()
}
function subscribe(notify: () => void) {
  if (!listeners.size && typeof indexedDB !== 'undefined') void load().catch(() => {})
  listeners.add(notify)
  return () => { listeners.delete(notify) }
}
const skip = () => () => {}
export const usePhoto = (active = true) => useSyncExternalStore(active ? subscribe : skip, active ? currentPhoto : () => null, () => null)
