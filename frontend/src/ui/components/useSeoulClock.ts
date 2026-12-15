import { useSyncExternalStore } from 'react';
import { useSettingsPreferences } from '../../settingsPreferences';
import { zonedClock } from '../utils/calendarTimeZone';
import { seoulTodayNow } from '../../koreaTime';

// 여러 달력이 동시에 열려도 타이머와 복귀 감지는 한 벌만 둬요.
const MINUTE = 60_000;
const listeners = new Set<() => void>();
let cancelTimer: (() => void) | undefined;

function schedule() {
  cancelTimer?.();
  // 테스트 중 시계가 바뀌어도 등록 당시의 타이머로 해제해요.
  const clear = clearTimeout;
  const timer = setTimeout(refresh, MINUTE - Date.now() % MINUTE);
  cancelTimer = () => clear(timer);
}

// 기기가 잠들어 몇 분이 지나도 누적하지 않고 실제 시각과 다음 분 경계를 다시 읽어요.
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

// 날짜만 필요한 화면은 같은 날짜 안에서는 다시 그리지 않아요.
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
