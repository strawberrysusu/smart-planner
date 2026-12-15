import { useCallback, useEffect, type RefObject } from 'react'
import { tr } from './i18n'
import { setLeaveGuard } from './leaveGuard'

export function useEditorGuard(dirty: boolean, onClose: () => void, saving?: RefObject<boolean>) {
  const canLeave = useCallback(() => {
    if (saving?.current) return false
    return !dirty || window.confirm(tr('저장하지 않은 변경 사항을 버릴까요?'))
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
    if (canLeave()) onClose()
  }
}
