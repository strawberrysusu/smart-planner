import type { ViewMode } from '../types/calendar';

export const VIEW_LABELS: Record<ViewMode, { label: string; shortcut: string; icon: string }> = {
  schedule: { label: '스케줄', shortcut: 'A', icon: 'view_agenda' },
  day: { label: '일간', shortcut: 'D', icon: 'view_day' },
  '2day': { label: '2일', shortcut: '2', icon: 'splitscreen' },
  '3day': { label: '3일', shortcut: '3', icon: 'view_column' },
  days: { label: '{0}일##보기', shortcut: '', icon: 'view_column' },
  week: { label: '주간', shortcut: 'W', icon: 'calendar_view_week' },
  month: { label: '월간', shortcut: 'M', icon: 'calendar_view_month' },
};
