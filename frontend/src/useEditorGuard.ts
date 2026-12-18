import { useCallback, useEffect, useRef, type RefObject } from 'react'
import { tr } from './i18n'
import { setLeaveGuard } from './leaveGuard'
import { confirmDialog } from './ui/confirmDialog'

export function useEditorGuard(dirty: boolean, onClose: () => void, saving?: RefObject<boolean>) {
  const pending = useRef<Promise<boolean> | null>(null)
  const canLeave = useCallback(() => {
    if (saving?.current) return false
    if (!dirty) return true
    if (!pending.current) {
      const request = confirmDialog({
        message: tr('저장하지 않은 변경 사항을 버릴까요?'),
        confirmLabel: tr('버리기'),
        cancelLabel: tr('취소'),
        danger: true,
      })
      const tracked = request.then((ok) => {
        if (pending.current === tracked) pending.current = null
        return ok
      })
      pending.current = tracked
    }
    return pending.current
  }, [dirty, saving])

  useEffect(() => {
    setLeaveGuard(canLeave)
    function warn(event: BeforeUnloadEvent) {
      if (dirty || saving?.current) event.preventDefault()
    }
    window.addEventListener('beforeunload', warn)
    return () => {
      setLeaveGuard(null)
      window.removeEventListener('beforeunload', warn)
    }
  }, [canLeave, dirty, saving])

  return function dismiss() {
    const result = canLeave()
    if (result === true) {
      onClose()
      return
    }
    if (typeof result !== 'boolean') void result.then((ok) => { if (ok) onClose() })
  }
}
