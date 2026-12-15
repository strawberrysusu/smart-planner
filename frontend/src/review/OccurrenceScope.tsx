import { useEffect, useRef, useState } from 'react'
import { tr } from '../i18n'
import { scopeNames, type OccurrenceScope, type ScopePrompt } from './seriesActions'

export function ScopeDialog({ prompt, onClose }: { prompt: ScopePrompt; onClose: (choice: OccurrenceScope | null) => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [choice, setChoice] = useState<OccurrenceScope>('THIS')
  const { view, deleting } = prompt
  const counts = { THIS: 1, FOLLOWING: view.following, ALL: view.count }
  useEffect(() => {
    const el = dialog.current
    el?.showModal()
    return () => el?.close()
  }, [])
  return <dialog ref={dialog} aria-labelledby="scope-title" aria-describedby="scope-help"
    onCancel={e => { e.preventDefault(); onClose(null) }}
    className="m-auto w-[min(92vw,410px)] max-h-[90dvh] overflow-y-auto rounded-2xl p-5 bg-light-surface text-light-on-surface dark:bg-dark-surface dark:text-dark-on-surface backdrop:bg-black/45 shadow-xl">
    <h2 id="scope-title" className="text-lg font-bold">{deleting ? tr('어떤 일정을 삭제할까요?') : tr('어떤 일정에 변경 사항을 적용할까요?')}</h2>
    <p className="mt-2 text-sm break-all">{view.schedule.date} · {view.schedule.title}</p>
    <fieldset className="my-4 grid gap-2">
      <legend className="sr-only">{tr('적용 범위 ')}</legend>
      {(Object.keys(scopeNames) as OccurrenceScope[]).map(value => <label key={value}
        className={'flex items-center gap-3 rounded-xl border px-3 py-3 cursor-pointer text-sm ' + (choice === value ? 'border-current font-semibold' : 'border-current/20')}>
        <input type="radio" name="series-scope" value={value} checked={choice === value} onChange={() => setChoice(value)} />
        <span className="grow">{tr(scopeNames[value])}</span><span className="tabular-nums">{tr('{0}건', counts[value])}</span>
      </label>)}
    </fieldset>
    <div id="scope-help" className="text-sm leading-relaxed break-keep">
      {choice === 'FOLLOWING' && <p>{tr('처음 등록한 회차 순서로 {0}부터 적용해요.', view.originalDate)}</p>}
      <p>{deleting ? tr('선택한 일정은 휴지통에서 30일 동안 하나씩 복원할 수 있어요.') : tr('수정한 항목만 선택한 일정에 반영돼요.')}</p>
      {!deleting && prompt.memoNotice && <p className="mt-2 font-semibold">{prompt.memoNotice}</p>}
    </div>
    <div className="mt-5 flex justify-end gap-2">
      <button type="button" onClick={() => onClose(null)} className="rounded-full px-4 min-h-11 border border-current/30">{tr('취소')}</button>
      <button type="button" onClick={() => onClose(choice)} className={'rounded-full px-5 min-h-11 font-semibold ' + (deleting ? 'bg-red-700 text-white' : 'bg-light-ink text-light-on-ink dark:bg-dark-ink dark:text-dark-on-ink')}>
        {deleting ? tr('{0}건 삭제', counts[choice]) : tr('{0}건 저장', counts[choice])}
      </button>
    </div>
  </dialog>
}
