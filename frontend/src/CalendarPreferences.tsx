// 이 파일 한눈에 보기: CalendarPreferences.tsx
// 설정 화면에서 "언어·달력·알림·접근성"을 고르는 부분이에요.
// 왼쪽의 작은 아이콘과 오른쪽의 드롭다운/켜기 버튼으로 한 줄씩 보여 줘요.
// 고른 값은 settingsPreferences.ts가 이 브라우저에 기억하고, 고른 언어에 따라
// 이 화면의 단어와 나라·언어 이름은 settingsI18n.ts가 바꿔 줘요.
//
// [모바일에서 읽기 좋게]
// 화면이 좁으면 오른쪽 조작부가 다음 줄로 내려가요. 버튼은 손가락으로 누르기 좋게
// 최소 44px 높이를 두고, 글자는 design system의 label/body 크기를 써요.

import { ManualUpdate } from './ManualUpdate'
import { useEffect, useId, useState, type ReactNode } from 'react'
import { api, getCurrentUserId } from './api'
import { tr } from './i18n'
import SettingsReauth from './SettingsReauth'
import { hasSettingsProof } from './settingsProof'
import FlagSelect from './FlagSelect'
import {
  APPEARANCE_LABELS,
  MAP_APP_LABELS,
  TEXT_SIZE_LABELS,
  TIME_ZONE_LABELS,
  WEEKDAY_LABELS,
  holidayChoices,
  languageChoices,
  settingsText,
} from './settingsI18n'
import {
  useSettingsPreferences,
  type AppearanceMode,
  type MapApp,
  type TextSize,
  type TimeZoneId,
} from './settingsPreferences'
import { WEEK_START_ORDER } from './weekStart'

type Option<T extends string> = { value: T; label: string }

// 드롭다운의 차례는 언어와 상관없이 같게 둬요. 이름만 고른 언어로 바뀌어요.
const TIME_ZONE_ORDER: TimeZoneId[] = [
  'Asia/Seoul',
  'Asia/Tokyo',
  'America/New_York',
  'America/Los_Angeles',
  'Europe/London',
]
const MAP_APP_ORDER: MapApp[] = ['google', 'apple', 'naver', 'kakao']
const TEXT_SIZE_ORDER: TextSize[] = ['small', 'medium', 'large', 'xlarge']
const APPEARANCE_ORDER: AppearanceMode[] = ['system', 'light', 'dark']

// 공통 카드 껍데기예요. 위쪽에 굵은 제목과 설명을 두고, 아래에 한 줄씩 붙여요.
function PreferenceGroup({
  title,
  description,
  children,
}: {
  title: string
  description: string
  children: ReactNode
}) {
  const titleId = useId()
  return (
    <section
      aria-labelledby={titleId}
      className="rounded-lg border border-light-outline-variant bg-light-surface-container-lowest dark:border-dark-outline-variant dark:bg-dark-surface-container-low"
    >
      <header className="px-4 pb-3 pt-4">
        <h2
          id={titleId}
          className="m-0 font-title text-title-md font-bold text-light-on-surface dark:text-dark-on-surface"
        >
          {title}
        </h2>
        <p className="mt-1 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
          {description}
        </p>
      </header>
      <div className="border-t border-light-outline-variant/70 dark:border-dark-outline-variant/70">{children}</div>
    </section>
  )
}

// 한 줄: 아이콘 · 이름/설명 · 오른쪽 조작부.
// 조작부가 들어갈 자리가 부족하면 다음 줄로 내려가요(좁은 휴대폰).
function PreferenceRow({
  icon,
  label,
  hint,
  control,
  htmlFor,
  labelId,
}: {
  icon: string
  label: string
  hint?: string
  control: ReactNode
  htmlFor?: string
  labelId?: string
}) {
  const text = (
    <>
      <span
        id={labelId}
        className="font-body text-body-md font-medium text-light-on-surface dark:text-dark-on-surface"
      >
        {label}
      </span>
      {hint !== undefined && (
        <span className="mt-0.5 block font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
          {hint}
        </span>
      )}
    </>
  )
  return (
    <div className="flex flex-wrap items-center gap-x-3 gap-y-2 px-3 py-3 transition-colors duration-state-change last:rounded-b-lg hover:bg-light-surface-container-low dark:hover:bg-dark-surface-container sm:px-4">
      <span
        className="grid size-8 shrink-0 place-items-center rounded-full bg-light-surface-container text-light-on-surface-variant dark:bg-dark-surface-container-high dark:text-dark-on-surface-variant"
        aria-hidden="true"
      >
        <span className="material-symbols-outlined text-[18px]">{icon}</span>
      </span>
      <span className="min-w-40 flex-1">
        {htmlFor === undefined ? (
          text
        ) : (
          <label htmlFor={htmlFor} className="block cursor-pointer">
            {text}
          </label>
        )}
      </span>
      <span className="ml-auto shrink-0">{control}</span>
    </div>
  )
}

// 국기가 없는 드롭다운. 브라우저 기본 화살표를 숨기고 오른쪽에 design system 아이콘을 둬요.
function PreferenceSelect<T extends string>({
  id,
  label,
  value,
  options,
  onChange,
}: {
  id: string
  label: string
  value: T
  options: Option<T>[]
  onChange: (value: T) => void
}) {
  const longest = options.reduce((max, option) => Math.max(max, option.label.length), 0)
  return (
    <span className="relative inline-flex items-center">
      <select
        id={id}
        aria-label={label}
        value={value}
        onChange={event => onChange(event.target.value as T)}
        className="settings-select"
        style={{ width: `${Math.max(9, Math.min(15, longest + 6))}rem` }}
      >
        {options.map(option => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </select>
      <span
        className="material-symbols-outlined pointer-events-none absolute right-2.5 text-[20px] text-light-on-surface-variant dark:text-dark-on-surface-variant"
        aria-hidden="true"
      >
        expand_more
      </span>
    </span>
  )
}

// 켜기/끄기 스위치. 버튼 전체 높이를 44px로 두어 손가락으로 누르기 쉽게 해요.
function PreferenceToggle({
  label,
  checked,
  onChange,
  labelledBy,
  role = 'switch',
}: {
  label: string
  checked: boolean
  onChange?: (checked: boolean) => void
  labelledBy?: string
  role?: 'switch' | 'button'
}) {
  return (
    <button
      type="button"
      {...(role === 'switch' ? { role, 'aria-checked': checked } : { 'aria-pressed': checked })}
      aria-label={labelledBy === undefined ? label : undefined}
      aria-labelledby={labelledBy}
      disabled={!onChange}
      onClick={() => onChange?.(!checked)}
      className="inline-flex min-h-11 items-center rounded-full p-0 disabled:cursor-not-allowed disabled:opacity-50 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-light-primary dark:focus-visible:outline-dark-primary"
    >
      <span
        className={`relative inline-flex h-6 w-11 shrink-0 items-center rounded-full p-0.5 transition-colors duration-state-change ${
          checked
            ? 'bg-light-primary-container dark:bg-dark-primary-container'
            : 'border border-light-outline-variant bg-light-surface-container-highest dark:border-dark-outline-variant dark:bg-dark-surface-container-highest'
        }`}
      >
        <span
          className={`inline-block size-4 rounded-full bg-white shadow-sm transition-transform duration-state-change ${
            checked ? 'translate-x-5' : 'translate-x-0'
          }`}
        />
      </span>
    </button>
  )
}

type DeviceStatus = { enabled: boolean; minutes: number }

function DeviceSession() {
  const [status, setStatus] = useState<DeviceStatus | null>(null)
  const [pending, setPending] = useState<boolean | null>(null)
  const [busy, setBusy] = useState(false)
  const [message, setMessage] = useState('')
  const owner = getCurrentUserId()
  useEffect(() => {
    if (owner === null) return
    let active = true
    api<DeviceStatus>('GET', '/api/auth/auto-logout', undefined, { background: true }).then(result => {
      if (!active || owner !== getCurrentUserId()) return
      if (result.ok) setStatus(result.data)
      else setMessage(result.message)
    })
    return () => { active = false }
  }, [owner])
  async function change(enabled: boolean) {
    if (busy || owner !== getCurrentUserId()) return
    if (!hasSettingsProof()) { setPending(enabled); return }
    setPending(null)
    setBusy(true)
    const result = await api<DeviceStatus>('POST', '/api/settings/auto-logout', { enabled })
    setBusy(false)
    if (owner !== getCurrentUserId()) return
    if (result.ok) setStatus(result.data)
    setMessage(result.ok ? '' : result.message)
  }
  if (owner === null) return null
  return <>
    <PreferenceRow icon="schedule" label={tr('자동 로그아웃')}
      hint={status?.enabled ? tr('이 기기에서 {0}분 동안 활동이 없으면 로그아웃합니다.', status.minutes)
        : status ? tr('이 기기에서 로그인을 유지합니다. 공용 기기에서는 자동 로그아웃을 켜세요.') : ''}
      control={status && <PreferenceToggle label={tr('자동 로그아웃')} checked={status.enabled}
        onChange={busy ? undefined : next => void change(next)} />} />
    {message && <p role="alert" className="px-4 pb-3 text-sm">{message}</p>}
    {pending !== null && <SettingsReauth onCancel={() => setPending(null)} onSuccess={() => void change(pending)} />}
  </>
}

function CalendarPreferences({ children }: { children?: ReactNode }) {
  const { preferences, update } = useSettingsPreferences()
  const [pendingZone, setPendingZone] = useState<TimeZoneId | null>(null)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  async function saveZone(timezone: TimeZoneId) {
    if (saving) return
    setError('')
    if (getCurrentUserId() === null) return update('timeZone', timezone)
    if (!hasSettingsProof()) {
      setPendingZone(timezone)
      return
    }
    setPendingZone(null)
    setSaving(true)
    const result = await api<{ timezone: TimeZoneId }>('PUT', '/api/settings/timezone', { timezone })
    setSaving(false)
    if (result.ok && result.data) update('timeZone', result.data.timezone)
    else setError(result.message)
  }
  const t = settingsText(preferences.language)
  const snow = tr('겨울 눈 효과')
  const languageOptions = languageChoices(preferences.language)
  const holidayOptions = holidayChoices(preferences.language)
  const weekStartOptions = WEEK_START_ORDER.map(value => ({
    value,
    label: WEEKDAY_LABELS[preferences.language][value],
  }))
  const timeZoneOptions = TIME_ZONE_ORDER.map(value => ({
    value,
    label: TIME_ZONE_LABELS[preferences.language][value],
  }))
  const mapAppOptions = MAP_APP_ORDER.map(value => ({
    value,
    label: MAP_APP_LABELS[preferences.language][value],
  }))
  const textSizeOptions = TEXT_SIZE_ORDER.map(value => ({
    value,
    label: TEXT_SIZE_LABELS[preferences.language][value],
  }))
  const appearanceOptions = APPEARANCE_ORDER.map(value => ({
    value,
    label: APPEARANCE_LABELS[preferences.language][value],
  }))

  // useId로 만든 이름표는 화면마다 겹치지 않아요. 국기 목록은 버튼 id와 이름표 id를 따로 둬요.
  const languageLabelId = useId()
  const languageSelectId = useId()
  const holidaysLabelId = useId()
  const holidaysSelectId = useId()
  const weekStartId = useId()
  const weekNumbersId = useId()
  const lunarId = useId()
  const timeZoneId = useId()
  const autoCompleteId = useId()
  const mapAppId = useId()
  const appNotificationsId = useId()
  const todaysEventsId = useId()
  const textSizeId = useId()
  const appearanceId = useId()
  const saturdayId = useId()

  return (
    <div className="settings-preferences flex flex-col gap-gutter-lg">
      <PreferenceGroup title={t.generalGroup} description={t.generalDesc}>
        <PreferenceRow
          icon="language"
          label={t.language}
          hint={t.languageHint}
          labelId={languageLabelId}
          control={
            <FlagSelect
              id={languageSelectId}
              label={t.language}
              labelId={languageLabelId}
              value={preferences.language}
              options={languageOptions}
              onChange={value => update('language', value)}
            />
          }
        />
        <PreferenceRow
          icon="partly_cloudy_night"
          label={snow}
          hint={tr('설정·목표 화면에 눈이 내려요. 12~2월에만 보여요')}
          control={
            <PreferenceToggle
              role="button"
              label={snow}
              checked={preferences.winterBackground}
              onChange={value => update('winterBackground', value)}
            />
          }
        />
        <DeviceSession />
        <PreferenceRow icon="restore" label={tr('앱 업데이트')} hint={tr('작성 중인 내용을 저장한 뒤 업데이트하세요.')} control={<ManualUpdate />} />
      </PreferenceGroup>

      {children}
      <PreferenceGroup title={t.calendarGroup} description={t.calendarDesc}>
        <PreferenceRow
          icon="celebration"
          label={t.holidays}
          hint={t.holidaysHint}
          labelId={holidaysLabelId}
          control={
            <FlagSelect
              id={holidaysSelectId}
              label={t.holidays}
              labelId={holidaysLabelId}
              value={preferences.publicHolidays}
              options={holidayOptions}
              onChange={value => update('publicHolidays', value)}
            />
          }
        />
        <PreferenceRow
          icon="view_week"
          label={t.weekStart}
          hint={t.weekStartHint}
          htmlFor={weekStartId}
          control={
            <PreferenceSelect
              id={weekStartId}
              label={t.weekStart}
              value={preferences.weekStartsOn}
              options={weekStartOptions}
              onChange={value => update('weekStartsOn', value)}
            />
          }
        />
        <PreferenceRow
          icon="tag"
          label={t.weekNumbers}
          hint={t.weekNumbersHint}
          labelId={weekNumbersId}
          control={
            <PreferenceToggle
              label={t.weekNumbers}
              labelledBy={weekNumbersId}
              checked={preferences.weekNumbers}
              onChange={value => update('weekNumbers', value)}
            />
          }
        />
        <PreferenceRow
          icon="nights_stay"
          label={t.lunar}
          hint={t.lunarHint}
          labelId={lunarId}
          control={
            <PreferenceToggle
              label={t.lunar}
              labelledBy={lunarId}
              checked={preferences.lunarCalendar}
              onChange={value => update('lunarCalendar', value)}
            />
          }
        />
        <PreferenceRow
          icon="schedule"
          label={t.timeZone}
          hint={t.timeZoneHint}
          htmlFor={timeZoneId}
          control={
            <PreferenceSelect
              id={timeZoneId}
              label={t.timeZone}
              value={preferences.timeZone}
              options={timeZoneOptions}
              onChange={saveZone}
            />
          }
        />
        {pendingZone && <SettingsReauth onCancel={() => setPendingZone(null)} onSuccess={() => void saveZone(pendingZone)} />}
        {error && <p role="alert">{error}</p>}
        <PreferenceRow
          icon="auto_awesome"
          label={t.autoComplete}
          hint={t.autoCompleteHint}
          labelId={autoCompleteId}
          control={
            <PreferenceToggle
              label={t.autoComplete}
              labelledBy={autoCompleteId}
              checked={preferences.eventAutoComplete}
              onChange={value => update('eventAutoComplete', value)}
            />
          }
        />
        <PreferenceRow
          icon="map"
          label={t.mapApp}
          hint={t.mapAppHint}
          htmlFor={mapAppId}
          control={
            <PreferenceSelect
              id={mapAppId}
              label={t.mapApp}
              value={preferences.defaultMapApp}
              options={mapAppOptions}
              onChange={value => update('defaultMapApp', value)}
            />
          }
        />
      </PreferenceGroup>

      <PreferenceGroup title={t.notificationsGroup} description={t.notificationsDesc}>
        <PreferenceRow
          icon="notifications_active"
          label={t.appNotifications}
          hint={t.appNotificationsHint}
          labelId={appNotificationsId}
          control={
            <PreferenceToggle
              label={t.appNotifications}
              labelledBy={appNotificationsId}
              checked={preferences.appNotifications}
              onChange={value => update('appNotifications', value)}
            />
          }
        />
        <PreferenceRow
          icon="today"
          label={t.todaysEvents}
          hint={t.todaysEventsHint}
          labelId={todaysEventsId}
          control={
            <PreferenceToggle
              label={t.todaysEvents}
              labelledBy={todaysEventsId}
              checked={false}
            />
          }
        />
      </PreferenceGroup>

      <PreferenceGroup title={t.accessibilityGroup} description={t.accessibilityDesc}>
        <PreferenceRow
          icon="format_size"
          label={t.textSize}
          hint={t.textSizeHint}
          htmlFor={textSizeId}
          control={
            <PreferenceSelect
              id={textSizeId}
              label={t.textSize}
              value={preferences.textSize}
              options={textSizeOptions}
              onChange={value => update('textSize', value)}
            />
          }
        />
        <PreferenceRow
          icon="contrast"
          label={t.appearance}
          hint={t.appearanceHint}
          htmlFor={appearanceId}
          control={
            <PreferenceSelect
              id={appearanceId}
              label={t.appearance}
              value={preferences.appearance}
              options={appearanceOptions}
              onChange={value => update('appearance', value)}
            />
          }
        />
        <PreferenceRow
          icon="palette"
          label={t.saturdayBlue}
          hint={t.saturdayBlueHint}
          labelId={saturdayId}
          control={
            <PreferenceToggle
              label={t.saturdayBlue}
              labelledBy={saturdayId}
              checked={preferences.saturdayBlue}
              onChange={value => update('saturdayBlue', value)}
            />
          }
        />
      </PreferenceGroup>

      <div className="flex flex-col gap-1 px-1">
        <p className="flex items-center gap-1.5 font-body text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
          <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
            cloud_done
          </span>
          {t.note}
        </p>
      </div>
    </div>
  )
}

export default CalendarPreferences
