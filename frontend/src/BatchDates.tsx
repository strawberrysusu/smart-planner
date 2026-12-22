import { useState } from 'react'
import type { BatchSelection } from './batchRegistration'
import { buildMonthCells, koreanDate, todayKey } from './dates'
import { useSettingsPreferences } from './settingsPreferences'
import { weekColumnWeekday, weekdayOrder } from './weekStart'
import type { Label } from './types'
import './BatchDates.css'
import { formatMonthDay } from './ui/utils/calendarUtils'
import { tr, trPreset, weekdayLabels } from './i18n'

export type { BatchSelection } from './batchRegistration'

type Props = {
  selected: string
  labels: Pick<Label, 'id' | 'name'>[]
  busy: boolean
  value: BatchSelection
  onChange: (value: BatchSelection) => void
}

export default function BatchDates({ selected, labels, busy, value, onChange }: Props) {
  const enabled = value.dates.length > 0
  return (
    <fieldset className="batch-dates" disabled={busy} aria-label={tr('여러 날짜에 등록')}>
      <label className="batch-toggle">
        <input type="checkbox" checked={enabled} onChange={event => onChange({
          dates: event.target.checked ? [selected] : [], labelId: null,
        })} />
        {tr('여러 날짜에 등록')}
      </label>
      {enabled && <Picker labels={labels} value={value} onChange={onChange} />}
    </fieldset>
  )
}

function Picker({ labels, value, onChange }: Pick<Props, 'labels' | 'value' | 'onChange'>) {
  const { preferences } = useSettingsPreferences()
  const { weekStartsOn, saturdayBlue } = preferences
  function tone(index: number) {
    const day = weekColumnWeekday(index % 7, weekStartsOn)
    return day === 0 ? 'red' : day === 6 ? (saturdayBlue ? 'blue' : 'red') : undefined
  }
  const { dates, labelId } = value
  const [monthIndex, setMonthIndex] = useState(() => {
    const [year, month] = dates[0].split('-').map(Number)
    return year * 12 + month - 1
  })
  const year = Math.floor(monthIndex / 12)
  const month = monthIndex % 12
  const today = todayKey()
  const chosen = new Set(dates)
  const missing = labelId !== null && !labels.some(label => label.id === labelId)

  function toggle(date: string) {
    const next = chosen.has(date) ? dates.filter(day => day !== date) : [...dates, date].sort()
    if (next.length) onChange({ ...value, dates: next })
  }

  return (
    <div className="batch-picker">
      <div className="batch-mode" role="group" aria-label={tr('등록 종류')}>
        <button type="button" aria-pressed={labelId === null} onClick={() => onChange({ dates, labelId: null })}>{tr('일정')}</button>
        <button type="button" aria-pressed={labelId !== null} disabled={!labels.length}
          onClick={() => onChange({ dates, labelId: missing || labelId === null ? labels[0].id : labelId })}>{tr('근무 라벨')}</button>
      </div>
      {!labels.length && <small>{tr('라벨이 없어요. 날짜 라벨의 ‘기타’에서 먼저 만들어 주세요.')}</small>}
      {labelId !== null && (
        <select aria-label={tr('근무 라벨 선택')} value={missing ? '' : labelId}
          onChange={event => onChange({ dates, labelId: Number(event.target.value) })}>
          {missing && <option disabled value="">{tr('라벨을 다시 선택해 주세요')}</option>}
          {labels.map(label => <option key={label.id} value={label.id}>{trPreset(label.name)}</option>)}
        </select>
      )}
      <div className="batch-month">
        <button type="button" disabled={year === 1900 && month === 0} aria-label={tr('일괄 등록 이전 달')} onClick={() => setMonthIndex(monthIndex - 1)}>‹</button>
        <strong aria-live="polite">{tr('{0}년 {1}월', year, month + 1)}</strong>
        <button type="button" disabled={year === 2999 && month === 11} aria-label={tr('일괄 등록 다음 달')} onClick={() => setMonthIndex(monthIndex + 1)}>›</button>
      </div>
      <div className="batch-grid">
        {weekdayOrder(weekdayLabels(), weekStartsOn).map((day, index) => <span key={day} data-tone={tone(index)} aria-hidden="true">{day}</span>)}
        {buildMonthCells(year, month, weekStartsOn).map((cell, index) => cell.inMonth ? (
          <button type="button" key={cell.key} data-tone={tone(index)} aria-label={tr('{0}년 {1}', year, koreanDate(cell.key))}
            aria-current={cell.key === today ? 'date' : undefined} aria-pressed={chosen.has(cell.key)}
            disabled={chosen.size === 1 && chosen.has(cell.key)} onClick={() => toggle(cell.key)}>
            {cell.day}
          </button>
        ) : <span key={cell.key} />)}
      </div>
      <strong role="status">{tr('날짜 {0}개 선택', chosen.size)}</strong>
      <div className="batch-list">
        {dates.map(date => (
          <button key={date} type="button" disabled={chosen.size === 1} onClick={() => toggle(date)}
            aria-label={tr('{0} 선택 해제', date)}>{date.slice(0, 4) === today.slice(0, 4) ? formatMonthDay(date) : tr('{0}년 {1}', date.slice(0, 4), formatMonthDay(date))}{chosen.size > 1 && ' ×'}</button>
        ))}
      </div>
    </div>
  )
}
