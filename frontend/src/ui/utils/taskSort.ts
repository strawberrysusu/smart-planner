import type { TaskItem } from '../types/calendar.ts';

export type TaskSort = 'manual' | 'date' | 'deadline' | 'starred' | 'title';

export function sortTasks(tasks: TaskItem[], order: TaskSort) {
  const title = new Intl.Collator(undefined, { numeric: true, sensitivity: 'base' });
  const deadline = (task: TaskItem) => task.dueDate ? task.dueDate + (task.dueTime || '24:00') : '9999-12-31';
  return [...tasks].sort((a, b) => {
    switch (order) {
      case 'manual': return a.createdAt - b.createdAt;
      case 'date': return b.createdAt - a.createdAt;
      case 'deadline': return deadline(a).localeCompare(deadline(b));
      case 'starred':
        return Number(b.starred) - Number(a.starred)
          || (a.starred ? (b.starredAt ?? b.createdAt) - (a.starredAt ?? a.createdAt) : 0);
      case 'title': return title.compare(a.title, b.title);
    }
  });
}
