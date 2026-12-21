import { useContext, useLayoutEffect, useRef, useState } from 'react'
import { getCurrentUserId } from '../../api'
import { defaultFrame, PhotoContext, usePhoto, usePhotoFrame } from '../../calendarPhoto'
import { resizePhoto } from '../../resizePhoto'
import { useSettingsPreferences } from '../../settingsPreferences'
import './EventQuickMenu.css'
import { tr } from '../../i18n'

export function BackgroundEditor({ onDone }: { onDone: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [collapsed, setCollapsed] = useState(false)
  useLayoutEffect(() => {
    const node = dialog.current!
    node.showModal()
    return () => node.close()
  }, [])
  const [notice, setNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [saving, setSaving] = useState(false)
  const lastSave = useRef(0)
  const photos = useContext(PhotoContext)
  const photo = usePhoto()
  const frame = usePhotoFrame()
  const contain = frame.fit === 'contain'
  const [suggest, setSuggest] = useState(false)
  async function adjust(next: typeof frame) {
    const id = ++lastSave.current
    setSaving(true)
    try {
      await photos?.saveFrame(next)
    } catch {
      setNotice(tr('배경을 저장하지 못했어요. 저장 공간과 권한을 확인해 주세요.'))
    } finally {
      if (id === lastSave.current) setSaving(false)
    }
  }
  const { preferences, update } = useSettingsPreferences()
  const changeButton = useRef<HTMLButtonElement>(null)
  const picker = useRef<HTMLInputElement>(null)
  const focusAfterChange = useRef<HTMLButtonElement | null>(null)
  useLayoutEffect(() => {
    if (busy) return
    focusAfterChange.current?.focus()
    focusAfterChange.current = null
  }, [busy, notice])
  async function changePhoto(file: File | null) {
    if (!file && !window.confirm(tr('배경 이미지를 해제할까요?'))) return
    setBusy(true)
    setNotice('')
    const owner = getCurrentUserId()
    let decoding = !!file
    try {
      let hints = { small: false, suggestFit: false, width: 0, height: 0 }
      const value = file ? await resizePhoto(file, size => { hints = size }) : null
      decoding = false
      if (!changeButton.current || owner !== getCurrentUserId()) return
      if (!photos) throw new Error('Storage unavailable')
      await photos.savePhoto(value)
      if (!changeButton.current || owner !== getCurrentUserId()) return
      setSuggest(hints.suggestFit && !contain)
      if (file) setNotice([
        tr('저장 해상도 {0} × {1}px', hints.width, hints.height),
        hints.small && !contain ? tr('사진이 작아 흐릿할 수 있어요') : '',
        hints.suggestFit && !contain ? tr('채우면 사진의 일부가 잘려요.') : '',
      ].filter(Boolean).join(' · '))
      if (!hints.suggestFit || contain) focusAfterChange.current = changeButton.current
    } catch {
      setNotice(decoding ? tr('사진을 열 수 없어요. JPG나 PNG로 다시 시도해 주세요.') : tr('배경을 저장하지 못했어요. 저장 공간과 권한을 확인해 주세요.'))
      focusAfterChange.current = changeButton.current
    } finally { setBusy(false) }
  }
  return (
    <dialog ref={dialog} aria-labelledby="photo-editor-title" onCancel={event => { event.preventDefault(); if (!busy && !saving) onDone() }}
      className="event-quick-menu photo-editor">
      <header className="flex items-center gap-2 px-2">
        <h2 id="photo-editor-title" className="font-semibold flex-1">{tr('배경 이미지')}</h2>
        <button type="button" className="size-11" aria-expanded={!collapsed} aria-label={collapsed ? tr('조절 패널 펼치기') : tr('조절 패널 접기')} onClick={() => setCollapsed(!collapsed)}>
          <span aria-hidden="true" className="material-symbols-outlined">{collapsed ? 'expand_less' : 'expand_more'}</span>
        </button>
        <button type="button" disabled={busy || saving} className="disabled:opacity-60 rounded-full px-4 min-h-11 bg-(--quick-accent) text-light-on-primary dark:text-dark-on-primary font-semibold" onClick={onDone}>{busy || saving ? tr('저장 중…') : tr('완료')}</button>
      </header>
      <div hidden={collapsed} className="photo-controls">
        <input ref={picker} hidden type="file" accept="image/*" onChange={e => {
          const file = e.target.files?.[0]
          e.target.value = ''
          if (file) void changePhoto(file)
        }} />
        {notice && <p className="px-2 text-sm" role="status">{notice}</p>}
        {suggest && <div className="flex items-center justify-between px-2 text-sm">
          {tr('전체 보기로 볼까요?')}
          <button type="button" className="min-h-11 px-2 underline" onClick={() => { setSuggest(false); void adjust({ ...frame, fit: 'contain' }) }}>{tr('적용')}</button>
        </div>}
        <button ref={changeButton} type="button" className="event-quick-item" disabled={busy} onClick={() => picker.current?.click()}>
          <span className="material-symbols-outlined" aria-hidden="true">palette</span>
          <span>{tr('배경 이미지 변경')}<small>{tr('이 브라우저에만 저장돼요.')}</small></span>
        </button>
        {photo && <>
          <button type="button" className="event-quick-item" disabled={busy || saving} onClick={() => changePhoto(null)}>
            <span className="material-symbols-outlined" aria-hidden="true">delete</span>{tr('배경 이미지 해제')}
          </button>
          <div role="group" aria-label={tr('맞춤 방식')} className="px-2 py-1 text-sm">
            <div className="mb-1 font-semibold">{tr('맞춤 방식')}</div>
            <div className="flex rounded-xl bg-current/5 p-1">
              {(['cover', 'contain'] as const).map(fit => (
                <button key={fit} type="button" disabled={busy}
                  aria-pressed={contain === (fit === 'contain')} onClick={() => { setSuggest(false); void adjust({ ...frame, fit }) }}
                  className="min-h-9 flex-1 rounded-lg aria-pressed:bg-(--quick-accent) aria-pressed:text-light-on-primary aria-pressed:dark:text-dark-on-primary">
                  {fit === 'cover' ? tr('채우기') : tr('전체 보기')}
                </button>
              ))}
            </div>
            {contain && <p className="mt-1 text-xs text-(--quick-muted)">{tr('확대와 위치는 채우기에서 조절할 수 있어요.')}</p>}
          </div>
          {([
            ['shade', tr('투명도'), 100 - preferences.photoShade],
            ['zoom', tr('사진 확대'), frame.zoom],
            ['x', tr('가로 위치'), frame.x],
            ['y', tr('세로 위치'), frame.y],
          ] as const).map(([key, label, value]) => (
            <label key={key} className="event-quick-item flex-wrap justify-between gap-y-0! has-disabled:opacity-50">
              {label}<span className="tabular-nums">{value}%</span>
              <input type="range" aria-label={label} aria-valuetext={`${value}%`} className="h-7 w-full min-w-0"
                min={key === 'zoom' ? 100 : 0} max={key === 'zoom' ? 250 : 100} value={value} disabled={busy || (contain && key !== 'shade')}
                onChange={e => {
                  const v = e.target.valueAsNumber
                  if (key === 'shade') update('photoShade', 100 - v)
                  else void adjust({ ...frame, [key]: v })
                }} />
            </label>
          ))}
          <button type="button" disabled={busy} className="event-quick-item disabled:opacity-50" onClick={() => { setSuggest(false); void adjust(defaultFrame) }}>
            <span className="material-symbols-outlined" aria-hidden="true">restore</span>{tr('원래대로')}
          </button>
        </>}
      </div>
    </dialog>
  )
}
