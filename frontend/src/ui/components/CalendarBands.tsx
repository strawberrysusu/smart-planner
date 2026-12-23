import type { CalendarEvent } from '../types/calendar'
import type { CalendarBand } from '../utils/calendarBands'
import { formatEventSchedule, formatMonthDay, getEventColorClasses, getPrimaryMemberConfig } from '../utils/calendarUtils'
import type { useEventQuickMenu } from './useEventQuickMenu'
import './CalendarBands.css'
import { tr } from '../../i18n'

type Props = {
  dates: string[]
  bands: CalendarBand[]
  selectedEventId: string | null
  quickMenu: ReturnType<typeof useEventQuickMenu>
  onSelectEvent: (event: CalendarEvent, date: string) => void
}

export function CalendarBands({ dates, bands, selectedEventId, quickMenu, onSelectEvent }: Props) {
  return <div className="calendar-bands" style={{ gridTemplateColumns: `repeat(${dates.length}, minmax(0, 1fr))` }}>
    {bands.map(({ event, first, last, lane, fromPrevious, intoNext }) => {
      const color = getEventColorClasses(event).chip
      const member = getPrimaryMemberConfig(event)
      const avatar = member?.avatarText
      const description = `${event.title} · ${formatEventSchedule(event)}`
      const length = last - first + 1
      return <div key={event.id}
        className={`calendar-band ${color} ${fromPrevious ? 'from-previous' : ''} ${intoNext ? 'into-next' : ''} ${event.id === selectedEventId ? 'is-focused' : ''} ${event.isAllDay ? 'is-all-day' : ''}`}
        style={{ gridColumn: `${first + 1} / span ${length}`, gridRow: lane + 1 }}>
        <div className="calendar-band-caption" aria-hidden="true">
          {fromPrevious && <span className="calendar-band-edge">‹</span>}
          <span className="calendar-band-name">{event.important && '★ '}{event.title}</span>
          {!event.isAllDay && length > 1 && <span className="calendar-band-time">{event.startTime} ~ {event.endTime}</span>}
          {avatar && member && (
            <span
              title={member.name}
              className={`calendar-band-member hidden sm:inline-flex items-center justify-center size-4 ml-auto rounded-full font-label text-[0.5625rem] leading-none shrink-0 ${member.badgeClass}`}
            >
              {avatar}
            </span>
          )}
          {intoNext && <span className="calendar-band-edge ml-auto">›</span>}
        </div>
        <div className="calendar-band-targets" style={{ gridTemplateColumns: `repeat(${length},minmax(0,1fr))` }}>
          {dates.slice(first, last + 1).map(iso => <button key={iso} type="button" {...quickMenu(event)}
            title={description} aria-label={tr('{0} · {1} 열기', description, formatMonthDay(iso))}
            onClick={e => { e.stopPropagation(); onSelectEvent(event, iso) }}
            className={`${color} calendar-band-day`}>
            <span className="sr-only">{event.important && '★ '}{event.title}</span>
          </button>)}
        </div>
      </div>
    })}
  </div>
}
