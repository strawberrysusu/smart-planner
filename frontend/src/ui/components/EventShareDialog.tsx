import { eventZone, storageZone } from '../utils/calendarTimeZone'
import { useId, useLayoutEffect, useRef, useState } from 'react'
import type { CalendarEvent } from '../types/calendar'
import { copyEventText, eventText } from '../utils/eventShare'
import { googleCalendarDraft } from '../utils/googleCalendar'
import { tr } from '../../i18n'

type Props = {
  event: CalendarEvent
  mode: 'share' | 'copyText'
  onClose: () => void
  onNotice: (text: string) => void
}

export function EventShareDialog(props: Props) {
  // 다른 일정을 열면 장소 포함 선택과 진행 중이던 요청을 이어받지 않아요.
  return <SharePreview key={`${props.mode}:${props.event.id}:${props.event.address ?? ''}`} {...props} />
}

function SharePreview({ event, mode, onClose, onNotice }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const preview = useRef<HTMLTextAreaElement>(null)
  const titleId = useId()
  const hintId = useId()
  const [includeAddress, setIncludeAddress] = useState(false)
  const [busy, setBusy] = useState(false)
  const [shareFailed, setShareFailed] = useState(false)
  const [openFailed, setOpenFailed] = useState(false)
  const [manual, setManual] = useState(mode === 'copyText')
  const canShare = mode === 'share' && typeof navigator !== 'undefined' && typeof navigator.share === 'function'
  const withAddress = mode === 'share' && includeAddress
  const google = mode === 'share' ? googleCalendarDraft(event, withAddress) : null
  let text = ''
  try {
    text = eventText(event, withAddress)
  } catch {
    // 손상된 옛 일정의 다음 날 계산이 실패해도 창을 닫을 수 있어야 해요.
  }

  function openGoogleCalendar() {
    if (busy || !text || !google || 'error' in google) return
    try {
      // noopener일 때는 정상적으로 열려도 null이므로 저장이나 성공을 단정하지 않아요.
      window.open(google.url, '_blank', 'noopener,noreferrer')
      setOpenFailed(false)
    } catch {
      setOpenFailed(true)
    }
  }

  function selectText() {
    preview.current?.focus()
    preview.current?.select()
  }

  useLayoutEffect(() => {
    const el = dialog.current!
    const opener = document.activeElement as HTMLElement | null
    // 기본 모달이 배경으로의 포커스 이동을 막아요. 자동 복사에 실패해 열린 창에서는 글만 선택해요.
    el.showModal()
    if (mode === 'copyText') selectText()
    else el.querySelector('button')?.focus()
    return () => {
      el.close()
      const active = document.activeElement
      if (opener?.isConnected && (active === document.body || el.contains(active))) {
        opener.focus({ preventScroll: true })
      }
    }
  }, [mode])

  function dismiss() {
    // 네이티브 모달을 먼저 닫아야 부모가 뒤쪽 일정 카드로 포커스를 돌려줄 수 있어요.
    dialog.current?.close()
    onClose()
  }

  async function copy() {
    setBusy(true)
    const copied = await copyEventText(text)
    if (!dialog.current?.open) return
    setBusy(false)
    if (copied) {
      onNotice(tr('일정 내용을 복사했어요.'))
      dismiss()
    } else {
      setManual(true)
      selectText()
    }
  }

  async function share() {
    setBusy(true)
    try {
      // 미리보기와 같은 글만, 사용자가 공유하기를 누른 순간에만 전달해요.
      await navigator.share({ text })
    } catch (error) {
      // 공유 창을 취소해도 자동으로 클립보드에 쓰거나 오류를 표시하지 않아요.
      if (dialog.current?.open && (error as Error | null)?.name !== 'AbortError') setShareFailed(true)
      return
    } finally {
      if (dialog.current?.open) setBusy(false)
    }
    if (dialog.current?.open) dismiss()
  }

  return (
    <dialog ref={dialog} role="dialog" aria-modal="true" aria-labelledby={titleId} aria-describedby={hintId}
      onCancel={e => { e.preventDefault(); dismiss() }}
      onKeyDown={e => {
        e.stopPropagation()
        if (e.key === 'Escape') { e.preventDefault(); dismiss() }
      }}
      onClick={e => { if (e.target === e.currentTarget) dismiss() }}
      className="m-auto w-[calc(100%-1.5rem)] max-w-md max-h-[90dvh] overflow-y-auto overscroll-contain rounded-2xl bg-light-surface-container-lowest text-light-on-surface shadow-xl backdrop:bg-black/50 dark:bg-dark-surface-container-low dark:text-dark-on-surface dark:scheme-dark">
      <div className="space-y-3 px-4 pt-3 pb-5 sm:px-6">
        <header className="flex items-center justify-between gap-3">
          <h2 id={titleId} className="text-lg font-bold">{mode === 'share' ? tr('일정 공유') : tr('일정 내용 복사')}</h2>
          <button type="button" onClick={dismiss} className="min-h-11 min-w-11 rounded-lg text-light-primary dark:text-dark-primary">{tr('닫기')}</button>
        </header>
        <textarea ref={preview} value={text} readOnly rows={4} aria-label={tr('일정 내용 미리보기')} aria-describedby={hintId}
          className="block field-sizing-content min-h-24 max-h-[38dvh] resize-none! bg-light-surface-container-low! text-light-on-surface! border-light-outline-variant! dark:bg-dark-surface! dark:text-dark-on-surface! dark:border-dark-outline!" />
        {mode === 'share' && typeof event.address === 'string' && event.address.trim() && (
          <label className="flex min-h-11 cursor-pointer items-center gap-2">
            <input type="checkbox" checked={includeAddress} disabled={busy} onChange={e => setIncludeAddress(e.target.checked)}
              className="size-5 accent-light-primary dark:accent-dark-primary" />
            {tr('장소 포함')}
          </label>
        )}
        <p id={hintId} role="status" className="text-sm leading-relaxed text-light-on-surface-variant dark:text-dark-on-surface-variant">
          {!text ? tr('일정 내용을 표시할 수 없어요. 날짜와 시각을 확인해 주세요.')
            : manual ? tr('자동 복사가 안 돼요. 내용을 선택한 뒤 복사 메뉴나 Ctrl+C, ⌘C를 사용하세요.')
            : !canShare ? tr('이 브라우저는 기기 공유를 지원하지 않아요. 내용을 복사하거나 직접 선택해 보내세요.')
            : shareFailed ? tr('공유 창을 열지 못했어요. 내용을 복사하거나 직접 선택해 보내세요.')
            : tr('미리보기에 보이는 내용만 공유해요.')}
        </p>
        <div className="flex flex-wrap gap-2">
          <button type="button" disabled={busy || !text} onClick={manual ? selectText : copy}
            className="min-h-11 flex-1 rounded-xl border border-light-outline-variant px-3 dark:border-dark-outline">
            {manual ? tr('전체 선택') : tr('내용 복사')}
          </button>
          {canShare && <button type="button" disabled={busy || !text} onClick={share}
            className="min-h-11 flex-1 rounded-xl bg-light-primary px-3 text-light-on-primary dark:bg-dark-primary dark:text-dark-on-primary">{tr('공유하기')}</button>}
        </div>
        {google && text && (
          <div className="space-y-2 border-t border-light-outline-variant pt-3 dark:border-dark-outline">
            <div id={`${hintId}-google`} className="space-y-1 text-sm leading-relaxed text-light-on-surface-variant dark:text-dark-on-surface-variant">
              {'error' in google ? <p role="status">{google.error}</p> : <>
                {google.defaultEnd && <p className="font-semibold">{eventZone(event) === storageZone
                  ? tr('종료 미정이라 시작 1시간 뒤인 {0}(한국 시간)로 설정해요.', google.defaultEnd)
                  : tr('종료 미정이라 시작 1시간 뒤인 {0}({1})로 설정해요.', google.defaultEnd, eventZone(event))}</p>}
                <p>{tr('버튼을 누르면 제목·일시{0}만 Google에 전달돼요. URL에 담긴 내용은 방문 기록이나 서버 로그에 남을 수 있어요.', withAddress ? tr('·장소') : '')}</p>
                <p>{tr('새 창에서 직접 저장하세요. 원본을 바꿔도 자동으로 업데이트되지 않아요.')}</p>
                {openFailed && <p role="alert">{tr('새 창을 열지 못했어요. 팝업 설정을 확인해 주세요.')}</p>}
              </>}
            </div>
            <button type="button" onClick={openGoogleCalendar} disabled={busy || 'error' in google}
              aria-describedby={`${hintId}-google`}
              className="min-h-11 w-full rounded-xl border border-light-primary px-3 font-semibold text-light-primary disabled:opacity-50 dark:border-dark-primary dark:text-dark-primary">
              {tr('Google 캘린더에 추가')}
            </button>
          </div>
        )}
      </div>
    </dialog>
  )
}
