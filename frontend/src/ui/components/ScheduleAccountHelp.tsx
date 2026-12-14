import { useId, useLayoutEffect, useRef, useState } from 'react'
import { api } from '../../api'

type Props = {
  email: string
  onLogout: () => void | Promise<void>
  disabled?: boolean
}

type Summary = { activeCount: number; googleLinked: boolean }
const title = '기존 일정이 안 보이나요?'

export function ScheduleAccountHelp({ email, onLogout, disabled }: Props) {
  const [open, setOpen] = useState(false)
  const [summary, setSummary] = useState<Summary | null>()
  const [leaving, setLeaving] = useState(false)
  const request = useRef(0)
  const trigger = useRef<HTMLButtonElement>(null)
  const dialog = useRef<HTMLDialogElement>(null)
  const titleId = useId()

  useLayoutEffect(() => {
    if (!open) return
    const el = dialog.current!
    el.showModal()
    el.querySelector('h2')?.focus()
    return () => el.close()
  }, [open])

  async function showHelp() {
    const current = ++request.current
    setOpen(true)
    setSummary(undefined)
    const { ok, data } = await api<Summary>('GET', '/api/calendar/account-summary', undefined, { background: true })
    if (request.current !== current) return
    setSummary(ok && data && Number.isSafeInteger(data.activeCount) && data.activeCount >= 0
      && typeof data.googleLinked === 'boolean' ? data : null)
  }

  function dismiss() {
    if (leaving) return
    dialog.current?.close()
    setOpen(false)
    trigger.current?.focus({ preventScroll: true })
  }

  async function switchAccount() {
    if (leaving) return
    setLeaving(true)
    try {
      await onLogout()
    } finally {
      setLeaving(false)
    }
  }

  return (
    <>
      <button ref={trigger} type="button" aria-haspopup="dialog" aria-expanded={open} disabled={disabled}
        className="min-h-10 self-start text-light-primary dark:text-dark-primary underline underline-offset-4"
        onClick={showHelp}>
        <span className="text-sm font-medium">{title}</span>
      </button>
      {open && (
        <dialog ref={dialog} role="dialog" aria-modal="true" aria-labelledby={titleId}
          className="m-auto w-[min(26rem,100%-1.5rem)] max-h-[calc(100dvh-1.5rem)] overflow-y-auto overscroll-contain rounded-2xl bg-light-surface-container-lowest dark:bg-dark-surface-container-low text-light-on-surface dark:text-dark-on-surface shadow-xl backdrop:bg-black/45"
          onCancel={e => { e.preventDefault(); dismiss() }}
          onKeyDown={e => {
            e.stopPropagation()
            if (e.key === 'Escape') { e.preventDefault(); dismiss() }
          }}
          onClick={e => { if (e.target === e.currentTarget) dismiss() }}>
          <div className="flex flex-col gap-3 p-5 text-sm leading-relaxed break-keep [overflow-wrap:anywhere]">
            <h2 id={titleId} tabIndex={-1} className="text-lg font-semibold outline-none">{title}</h2>
            <div className="rounded-xl bg-light-primary-soft dark:bg-dark-primary-soft p-3">
              <p>현재 로그인 이메일</p>
              <bdi className="block font-semibold">{email}</bdi>
              <p role="status" className="mt-1">
                {summary === undefined ? '일정 수와 Google 연결 상태를 확인하고 있어요.'
                  : summary === null ? '일정 수와 Google 연결 상태를 확인하지 못했어요.'
                  : `이 계정의 전체 개인 일정 ${summary.activeCount}건 · Google ${summary.googleLinked ? '연결됨' : '미연결'}`}
              </p>
            </div>
            {summary?.activeCount === 0 && (
              <p>기존 계정이 맞다면 <strong>일정 도구 &gt; 휴지통</strong>도 확인해 주세요.</p>
            )}
            <p><strong>내 달력</strong>에서 일정이 있는 월을 열고 해당 라벨이 켜져 있는지 확인해 주세요.</p>
            <p>위 이메일이 처음 가입한 주소와 같은지 확인해 주세요. 일정과 팀은 회원별로 저장되며, 별도 계정은 자동으로 합쳐지지 않아요.</p>
            <p className="text-light-error dark:text-dark-error">먼저 작업을 저장해 주세요. 로그아웃하면 이 탭의 저장하지 않은 초안이 삭제되고 다른 탭도 로그아웃돼요.</p>
            <div className="flex flex-col-reverse gap-2 sm:flex-row sm:justify-end">
              <button type="button" className="min-h-11 rounded-full px-4 hover:underline" disabled={leaving} onClick={dismiss}>취소</button>
              <button type="button" className="min-h-11 rounded-full px-4 py-2 bg-light-ink text-light-on-ink dark:bg-dark-ink dark:text-dark-on-ink"
                disabled={leaving} onClick={switchAccount}>
                {leaving ? '로그아웃 중...' : '로그아웃 후 기존 계정으로 로그인'}
              </button>
            </div>
          </div>
        </dialog>
      )}
    </>
  )
}
