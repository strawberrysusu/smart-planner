import React from 'react';
import { tr } from '../../i18n';
import { canLeavePage } from '../../leaveGuard';
import './CreatePopup.css';

export type CreateOptions = {
  anchorDate?: string;
  anchorHour?: number;
  switchKind?: (title: string, date: string) => void;
};

export function CreateTabs({ task, switchKind, title, date, confirmSwitch }: CreateOptions & {
  task?: boolean; confirmSwitch: boolean; title: string; date: string;
}): React.JSX.Element | null {
  if (!switchKind) return null;
  return <div className="create-tabs flex gap-2">
    {[false, true].map(isTask => (
      <button type="button" key={String(isTask)} aria-pressed={isTask === Boolean(task)}
        className="rounded-lg px-3 py-2 text-sm font-medium hover:bg-black/5 aria-pressed:bg-light-primary-soft aria-pressed:text-light-on-primary-soft dark:aria-pressed:bg-dark-primary-soft dark:aria-pressed:text-dark-on-primary-soft"
        onClick={async () => {
          if (isTask !== Boolean(task) && (!confirmSwitch || await canLeavePage())) switchKind(title, date);
        }}>{isTask ? tr('할 일') : tr('일정')}</button>
    ))}
  </div>;
}
