import { useCallback, useEffect, type RefObject } from 'react'
import { tr } from './i18n'
import { setLeaveGuard } from './leaveGuard'

// 브라우저 뒤로 가기와 입력 창의 닫기 버튼이 같은 기준으로 판단해요.
// 저장 버튼을 누른 직후 화면이 다시 그려지기 전에도 잠금을 확인해요.
export function useEditorGuard(dirty: boolean, onClose: () => void, saving?: RefObject<boolean>) {
  const canLeave = useCallback(() => {
    if (saving?.current) return false
    return !dirty || window.confirm(tr('저장하지 않은 변경 사항을 버릴까요?'))
  }, [dirty, saving])

  useEffect(() => {
    setLeaveGuard(canLeave)
    // 새로고침이나 탭 닫기는 브라우저가 자체 확인 창을 표시할지 결정해요.
    function warn(event: BeforeUnloadEvent) {
      if (dirty || saving?.current) event.preventDefault()
    }
    window.addEventListener('beforeunload', warn)
    return () => {
      setLeaveGuard(null)
      window.removeEventListener('beforeunload', warn)
    }
  }, [canLeave, dirty, saving])

  // 저장·삭제를 마친 경우에는 다시 묻지 않도록 원래 onClose를 직접 호출해요.
  return function dismiss() {
    if (canLeave()) onClose()
  }
}
