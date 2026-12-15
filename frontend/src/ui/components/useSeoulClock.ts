import { useSyncExternalStore } from 'react';
import { useSettingsPreferences } from '../../settingsPreferences';
import { zonedClock } from '../utils/calendarTimeZone';
import { seoulTodayNow } from '../../koreaTime';

const MINUTE = 60_000;
const listeners = new Set<() => void>();
let cancelTimer: (() => void) | undefined;

function schedule() {
  cancelTimer?.();
  const clear = clearTimeout;
  const timer = setTimeout(refresh, MINUTE - Date.now() % MINUTE);
  cancelTimer = () => clear(timer);
}

function refresh() {
  if (!listeners.size) return;
  schedule();
  listeners.forEach(notify => notify());
}

function subscribe(notify: () => void) {
  listeners.add(notify);
  if (listeners.size === 1) {
    schedule();
    document.addEventListener('visibilitychange', refresh);
    window.addEventListener('focus', refresh);
    window.addEventListener('pageshow', refresh);
    window.addEventListener('online', refresh);
  }
  return () => {
    listeners.delete(notify);
    if (listeners.size) return;
    cancelTimer?.();
    cancelTimer = undefined;
    document.removeEventListener('visibilitychange', refresh);
    window.removeEventListener('focus', refresh);
    window.removeEventListener('pageshow', refresh);
    window.removeEventListener('online', refresh);
  };
}

export function useSeoulToday() {
  return useSyncExternalStore(subscribe, seoulTodayNow, seoulTodayNow);
}

const currentMinute = () => Math.floor(Date.now() / MINUTE);

export function useCalendarToday() {
  const { timeZone } = useSettingsPreferences().preferences;
  const today = () => zonedClock(Date.now(), timeZone).slice(0, 10);
  return useSyncExternalStore(subscribe, today, today);
}

export function useCalendarClock() {
  const { timeZone } = useSettingsPreferences().preferences;
  const timestamp = useSyncExternalStore(subscribe, currentMinute, currentMinute);
  const now = zonedClock(timestamp * MINUTE, timeZone);
  const minuteOfDay = Number(now.slice(11, 13)) * 60 + Number(now.slice(14, 16));
  return { date: now.slice(0, 10), minuteOfDay, timeZone };
}
