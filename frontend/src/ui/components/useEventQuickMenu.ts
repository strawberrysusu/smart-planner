import { useEffect, useRef } from 'react';
import type { CalendarEvent } from '../types/calendar';
import { resolveEventCalendarId } from '../utils/calendarUtils';

export type OpenEventMenu = (event: CalendarEvent, x: number, y: number, trigger: HTMLElement) => void;

const HOLD_MS = 500;
const MOVE_PX = 10;
const FOLLOW_UP_MS = 800;

// 손을 뗄 때 브라우저가 뒤늦게 보내는 contextmenu와 click은 새 입력이 아니에요.
type FollowUp = { trigger: HTMLElement; until: number; blockClick: boolean };

export function useEventQuickMenu(onOpen?: OpenEventMenu): (event: CalendarEvent) => React.HTMLAttributes<HTMLElement> {
  const endPress = useRef<(() => void) | null>(null);
  const followUp = useRef<FollowUp | null>(null);
  const enabled = Boolean(onOpen);

  useEffect(() => () => {
    endPress.current?.();
    followUp.current = null;
  }, [enabled]);

  return (event) => {
    if (!onOpen || event.id.startsWith('t-') || event.isHoliday || resolveEventCalendarId(event) === 'holiday') return {};

    function isFollowUp(trigger: HTMLElement) {
      const last = followUp.current;
      return last?.trigger === trigger && Date.now() < last.until;
    }

    function startPress(trigger: HTMLElement, x: number, y: number) {
      // 같은 손가락에 pointerdown과 touchstart가 모두 와도 타이머는 하나만 둬요.
      if (endPress.current) return;
      const doc = trigger.ownerDocument;
      const gesture = { trigger, until: Infinity, blockClick: false };
      followUp.current = gesture;
      const timer = setTimeout(() => {
        if (!trigger.isConnected) return finish();
        gesture.blockClick = true;
        onOpen!(event, x, y, trigger);
      }, HOLD_MS);

      // 다른 카드나 빈 곳에 두 번째 손가락을 댄 경우에도 취소해요.
      function extraTouch(e: TouchEvent) {
        if (e.touches.length !== 1) finish();
      }
      function move(e: PointerEvent | TouchEvent) {
        const point = 'touches' in e ? e.touches[0] : e;
        if (!point || Math.hypot(point.clientX - x, point.clientY - y) > MOVE_PX) finish();
      }
      function finish() {
        clearTimeout(timer);
        gesture.until = Date.now() + FOLLOW_UP_MS;
        endPress.current = null;
        doc.removeEventListener('pointerdown', finish, true);
        doc.removeEventListener('touchstart', extraTouch, true);
        doc.removeEventListener('pointermove', move, true);
        doc.removeEventListener('touchmove', move, true);
        for (const name of endings) doc.removeEventListener(name, finish, true);
        doc.defaultView?.removeEventListener('blur', finish);
      }
      const endings = ['pointerup', 'pointercancel', 'touchend', 'touchcancel', 'scroll'];
      endPress.current = finish;
      doc.addEventListener('pointerdown', finish, true);
      doc.addEventListener('touchstart', extraTouch, { capture: true, passive: true });
      doc.addEventListener('pointermove', move, true);
      doc.addEventListener('touchmove', move, { capture: true, passive: true });
      for (const name of endings) doc.addEventListener(name, finish, true);
      doc.defaultView?.addEventListener('blur', finish);
    }

    return {
      'aria-haspopup': 'menu',
      'aria-keyshortcuts': 'ContextMenu',
      style: { WebkitTouchCallout: 'none', WebkitUserSelect: 'none', userSelect: 'none' },
      onPointerDown(e) {
        if (e.pointerType !== 'touch') followUp.current = null;
        else if (e.isPrimary) startPress(e.currentTarget, e.clientX, e.clientY);
      },
      onTouchStart(e) {
        if (e.touches.length !== 1) return;
        const point = e.touches[0];
        startPress(e.currentTarget, point.clientX, point.clientY);
      },
      onContextMenu(e) {
        e.preventDefault();
        e.stopPropagation();
        if (!isFollowUp(e.currentTarget)) onOpen(event, e.clientX, e.clientY, e.currentTarget);
      },
      // 기존 Enter·스페이스 선택과 onClick을 덮어쓰지 않도록 캡처 단계에서 처리해요.
      onKeyDownCapture(e) {
        if (e.key !== 'ContextMenu') {
          if (e.key === 'F10' && e.shiftKey && !e.ctrlKey && !e.altKey && !e.metaKey) e.preventDefault();
          followUp.current = null;
          return;
        }
        e.preventDefault();
        e.stopPropagation();
        if (e.repeat) return;
        endPress.current?.();
        const trigger = e.currentTarget;
        const rect = trigger.getBoundingClientRect();
        followUp.current = { trigger, until: Date.now() + FOLLOW_UP_MS, blockClick: false };
        onOpen(event, rect.left, rect.bottom, trigger);
      },
      onClickCapture(e) {
        if (!followUp.current?.blockClick || !isFollowUp(e.currentTarget)) return;
        e.preventDefault();
        e.stopPropagation();
        followUp.current.blockClick = false;
      },
    };
  };
}
