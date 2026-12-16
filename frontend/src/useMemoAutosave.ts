import { useCallback, useLayoutEffect, useRef, useState } from 'react'
import { LocalChangeConflict, type LocalPlanner, type PlannerStore } from './plannerStorage.ts'

type PlannerFields = Omit<LocalPlanner, 'pinnedMemo'>
type MemoStatus = 'saving' | 'saved' | 'failed'

type SaveFailure = 'conflict' | 'storage'

async function writePlanner(store: PlannerStore, data: LocalPlanner): Promise<SaveFailure | undefined> {
  try {
    await store.save(data)
  } catch (error) {
    return error instanceof LocalChangeConflict ? 'conflict' : 'storage'
  }
}

export function useMemoAutosave(store: PlannerStore | null, fields: PlannerFields, panelOpen: boolean) {
  const [pinnedMemo, setPinnedMemo] = useState(store?.initial.pinnedMemo ?? '')
  const [memoStatus, setMemoStatus] = useState<MemoStatus>()
  const [saveFailure, setSaveFailure] = useState<SaveFailure>()
  const draft = useRef(pinnedMemo)
  const dirty = useRef(false)
  const latestFields = useRef(fields)
  const timer = useRef<number | undefined>(undefined)
  const sequence = useRef({ value: 0 })
  const localSavePending = useRef(false)

  const save = useCallback(async (next: PlannerFields) => {
    if (!store) return false
    window.clearTimeout(timer.current)
    timer.current = undefined
    const request = ++sequence.current.value
    localSavePending.current = true
    const failure = await writePlanner(store, { ...next, pinnedMemo: draft.current })
    if (request === sequence.current.value) {
      localSavePending.current = false
      setSaveFailure(failure)
      if (dirty.current) setMemoStatus(failure ? 'failed' : 'saved')
      if (!failure) dirty.current = false
    }
    return !failure
  }, [store])

  const flush = useCallback(() => {
    if (timer.current !== undefined) void save(latestFields.current)
  }, [save])

  useLayoutEffect(() => {
    latestFields.current = fields
    void save(fields)
  }, [fields, save])

  useLayoutEffect(() => {
    if (!panelOpen) flush()
  }, [panelOpen, flush])

  useLayoutEffect(() => {
    const revision = sequence.current
    function warn(event: BeforeUnloadEvent) {
      if (!dirty.current) return
      flush()
      event.preventDefault()
    }
    window.addEventListener('beforeunload', warn)
    window.addEventListener('pagehide', flush)
    return () => {
      window.removeEventListener('beforeunload', warn)
      window.removeEventListener('pagehide', flush)
      flush()
      revision.value++
    }
  }, [flush])

  function onSavePinnedMemo(value: string) {
    if (draft.current === value) return
    draft.current = value
    setPinnedMemo(value)
    dirty.current = !!store || value !== ''
    if (!store) {
      setMemoStatus(dirty.current ? 'failed' : undefined)
      return
    }
    sequence.current.value++
    localSavePending.current = true
    setMemoStatus('saving')
    window.clearTimeout(timer.current)
    timer.current = window.setTimeout(flush, 450)
  }

  function onRetryMemo() {
    if (!store || !dirty.current || localSavePending.current) return
    setMemoStatus('saving')
    void save(latestFields.current)
  }

  return { pinnedMemo, memoStatus, onSavePinnedMemo, onRetryMemo, save, saveFailure, localSavePending }
}
