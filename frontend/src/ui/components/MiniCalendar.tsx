import { useState } from 'react';
import { dateToneClass, getCalendarDay } from '../../holidayStore';
import { tr, weekdayLabels } from '../../i18n';
import { lunarDisplay } from '../../lunarCalendar';
import { useSettingsPreferences } from '../../settingsPreferences';
import { weekColumnWeekday, weekdayOrder } from '../../weekStart';
import { formatMonthDay, formatMonthName, formatYearMonth, getMonthGridDates, getWeekDates, parseIsoDate } from '../utils/calendarUtils';
import { useCalendarToday } from './useSeoulClock';

interface MiniCalendarProps {
  selectedDate: string;
  showHolidays: boolean;
  onSelectDate: (date: string, lunar?: string) => void;
  onToday?: () => void;
  onHeaderClick?: () => void;
  expanded?: boolean;
}

export function MiniCalendar({ selectedDate, showHolidays, onSelectDate, onToday, onHeaderClick, expanded = false }: MiniCalendarProps) {
  const { preferences } = useSettingsPreferences();
  const saturdayBlue = preferences.saturdayBlue;
  const showLunar = preferences.lunarCalendar;
  const [lunarPreview, setLunarPreview] = useState<string | null>(null);
  if (!showLunar && lunarPreview) setLunarPreview(null);
  const summaryDate = lunarPreview ?? selectedDate;
  const summaryLunar = showLunar ? lunarDisplay(summaryDate, preferences.language) : null;
  const clearPreview = () => setLunarPreview(null);
  const today = useCalendarToday();
  const [preview, setPreview] = useState<{ from: string; anchor: string } | null>(null);
  if (preview && preview.from !== selectedDate) setPreview(null);
  const miniMonthAnchor = preview?.anchor ?? selectedDate;

  const weekStartsOn = preferences.weekStartsOn;
  const anchorDate = parseIsoDate(miniMonthAnchor);
  const miniYear = anchorDate.getFullYear();
  const miniMonth = anchorDate.getMonth();
  const monthCells = getMonthGridDates(miniYear, miniMonth, weekStartsOn);
  const activeWeekSet = new Set(getWeekDates(selectedDate, weekStartsOn));

  const shiftMiniMonth = (delta: number) => {
    const d = new Date(miniYear, miniMonth + delta, 1);
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    setPreview({ from: selectedDate, anchor: `${y}-${m}-01` });
  };

  return (
    <section aria-label={tr('{0} 미니 캘린더', formatYearMonth(miniMonthAnchor))}
      className={`flex flex-col gap-gutter-xs ${expanded ? 'flex-1 min-h-0' : 'shrink-0'}`}>
      <div className="flex items-center justify-between px-gutter-xs">
        <h2 className="font-title text-title-sm font-medium text-light-on-surface dark:text-dark-on-surface tabular-nums">
          {onHeaderClick ? (
            <button type="button" onClick={onHeaderClick} title={tr('캘린더로 돌아가기')}
              className="inline-flex min-h-9 items-center rounded-lg px-1 hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high">
              {formatMonthName(miniMonthAnchor)}
            </button>
          ) : formatYearMonth(miniMonthAnchor)}
        </h2>
        <div className="flex items-center gap-gutter-xs">
          {onToday && (
            <button type="button" className="md:hidden min-h-9 px-2 rounded-full font-label text-label-sm text-light-primary dark:text-dark-primary"
              onClick={onToday}>
              {tr('Today')}
            </button>
          )}
          <button
            type="button"
            onClick={() => shiftMiniMonth(-1)}
            aria-label={tr('이전 달')}
            className="w-7 h-7 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              chevron_left
            </span>
          </button>
          <button
            type="button"
            onClick={() => shiftMiniMonth(1)}
            aria-label={tr('다음 달')}
            className="w-7 h-7 rounded-full flex items-center justify-center text-light-on-surface-variant dark:text-dark-on-surface-variant hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high"
          >
            <span className="material-symbols-outlined text-[16px]" aria-hidden="true">
              chevron_right
            </span>
          </button>
        </div>
      </div>

      <div className={`grid grid-cols-7 text-center ${expanded ? 'flex-1 min-h-0 auto-rows-fr' : 'gap-y-0.5'}`}>
        {weekdayOrder(weekdayLabels(true), weekStartsOn).map((d, dIdx) => {
          const weekday = weekColumnWeekday(dIdx, weekStartsOn);
          return (
            <span
              key={`${d}-${dIdx}`}
              className={`font-label text-label-sm font-medium uppercase py-0.5 ${
                weekday === 0
                  ? 'kr-red-date'
                  : weekday === 6
                    ? saturdayBlue ? 'kr-blue-date' : 'kr-red-date'
                    : 'text-light-on-surface-variant dark:text-dark-on-surface-variant'
              }`}
            >
              {d}
            </span>
          );
        })}

        {monthCells.map((cell, idx) => {
          const isSelected = cell.iso === selectedDate;
          const isToday = cell.iso === today;
          const inActiveWeek = activeWeekSet.has(cell.iso);
          const colIdx = idx % 7;
          const day = getCalendarDay(cell.iso, showHolidays);
          const { holiday } = day;
          const lunar = showLunar ? lunarDisplay(cell.iso, preferences.language) : null;
          const dateLabel = [formatMonthDay(cell.iso), lunar?.fullLabel, holiday].filter(Boolean).join(', ');
          const toneClass = dateToneClass(day, saturdayBlue, isToday || isSelected);
          const hasTone = dateToneClass(day, saturdayBlue) !== '';

          let weekBg = '';
          if (inActiveWeek) {
            weekBg = 'bg-light-surface-container-high/80 dark:bg-dark-surface-container-high/80';
            if (colIdx === 0) weekBg += ' rounded-l-full';
            if (colIdx === 6) weekBg += ' rounded-r-full';
          }

          return (
            <div key={cell.iso} className={`flex flex-col items-center justify-center ${showLunar ? 'pt-0.5 pb-2' : 'py-0.5'} ${weekBg}`}>
              <button
                type="button"
                data-lunar-mark={lunar?.mark}
                onMouseEnter={lunar ? () => setLunarPreview(cell.iso) : undefined} onMouseLeave={clearPreview}
                onFocus={lunar ? () => setLunarPreview(cell.iso) : undefined} onBlur={clearPreview}
                onClick={() => { clearPreview(); onSelectDate(cell.iso, lunar?.fullLabel); }}
                aria-label={dateLabel}
                title={holiday || lunar ? dateLabel : undefined}
                aria-pressed={isSelected}
                aria-current={isToday ? 'date' : undefined}
                className={`relative size-[min(1.75rem,30px)] rounded-full font-mono text-mono-sm text-[length:min(0.75rem,15px)]! tabular-nums flex items-center justify-center transition-colors duration-state-change ${
                  isToday
                    ? 'bg-light-primary dark:bg-dark-primary text-light-on-primary dark:text-dark-on-primary font-semibold'
                    : isSelected
                      ? 'bg-light-tertiary-container dark:bg-dark-tertiary text-light-on-tertiary dark:text-dark-on-tertiary font-semibold'
                      : cell.inMonth
                        ? 'text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                        : 'text-light-on-surface-variant/55 dark:text-dark-on-surface-variant/50 hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high'
                } ${toneClass} ${hasTone && !cell.inMonth && !isSelected && !isToday ? 'opacity-65' : ''}`}
              >
                {cell.dayNum}
              </button>
            </div>
          );
        })}
      </div>
      {summaryLunar && (
        <div data-lunar-summary={summaryDate} role="status" className="text-center">
          {formatMonthDay(summaryDate)} · {summaryLunar.fullLabel}
        </div>
      )}
    </section>
  );
}
