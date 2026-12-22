import type { ViewMode } from '../types/calendar';

export const VIEW_LABELS: Record<ViewMode, { label: string; icon: string }> = {
  schedule: { label: '스케줄', icon: 'view_agenda' },
  day: { label: '일간', icon: 'view_day' },
  '2day': { label: '2일', icon: 'splitscreen' },
  '3day': { label: '3일', icon: 'view_column' },
  days: { label: '{0}일##보기', icon: 'view_column' },
  week: { label: '주간', icon: 'calendar_view_week' },
  month: { label: '월간', icon: 'calendar_view_month' },
};
