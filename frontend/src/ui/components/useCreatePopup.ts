import { useLayoutEffect, useRef } from 'react';

export function useCreatePopup(date?: string, hour?: number) {
  const ref = useRef<HTMLDivElement>(null);
  useLayoutEffect(() => {
    const popup = ref.current;
    if (!date || !popup) return;
    const anchor = document.querySelector(`.month-cell[data-restore-date="${date}"], [data-slot="${date}-${hour}"]`);
    if (!anchor) return;
    const position = () => {
      const rect = anchor.getBoundingClientRect();
      const width = popup.offsetWidth;
      const right = window.innerWidth - rect.right;
      const left = rect.left;
      if (Math.max(left, right) < width + 24 || rect.bottom < 0 || rect.top > window.innerHeight) {
        popup.removeAttribute('style');
        return;
      }
      popup.style.position = 'fixed';
      popup.style.left = (right > left ? rect.right + 10 : left - width - 10) + 'px';
      popup.style.top = Math.max(12, Math.min(window.innerHeight - popup.offsetHeight - 12,
        rect.top + (rect.height - popup.offsetHeight) / 2)) + 'px';
    };
    position();
    const observer = typeof ResizeObserver === 'undefined' ? null : new ResizeObserver(position);
    observer?.observe(popup);
    window.addEventListener('resize', position);
    window.addEventListener('scroll', position, true);
    return () => {
      observer?.disconnect();
      window.removeEventListener('resize', position);
      window.removeEventListener('scroll', position, true);
    };
  }, [date, hour]);
  return ref;
}
