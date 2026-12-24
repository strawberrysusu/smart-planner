import { useLayoutEffect, type KeyboardEvent, type RefObject } from 'react';

// 휴대폰에서는 창을 열 때 키보드를 띄우지 않고, 키보드가 떠도 보이는 높이 안에 창을 맞춘다.
export function useMobileDialog(enabled: boolean, popup: RefObject<HTMLElement | null>, frame: RefObject<HTMLElement | null>) {
  useLayoutEffect(() => {
    const dialog = popup.current;
    const layer = frame.current;
    if (!enabled || !dialog || !layer) return;
    if (!dialog.contains(document.activeElement)) dialog.focus({ preventScroll: true });

    // 가상 키보드가 떠도 100dvh는 그대로인 브라우저가 있다.
    const viewport = window.visualViewport;
    if (!viewport) return;
    const fit = () => {
      layer.style.top = viewport.offsetTop + 'px';
      layer.style.height = viewport.height + 'px';
    };
    fit();
    viewport.addEventListener('resize', fit);
    viewport.addEventListener('scroll', fit);
    return () => {
      viewport.removeEventListener('resize', fit);
      viewport.removeEventListener('scroll', fit);
      layer.style.top = '';
      layer.style.height = '';
    };
  }, [enabled, popup, frame]);
}

// 휴대폰 제목 칸의 Enter는 저장이 아니라 입력을 끝내는 '완료'다. 기본 동작을 막지 않으면 폼이 제출된다.
export function finishTitle(e: KeyboardEvent<HTMLInputElement>) {
  if (e.key !== 'Enter') return;
  e.preventDefault();
  // 한글 조합 중에 누른 '완료'는 13으로 온다. 조합할 글자를 고르는 Enter(229)일 때만 입력을 이어 간다.
  if (e.keyCode === 229 || (e.nativeEvent.isComposing && e.keyCode !== 13)) return;
  e.currentTarget.blur();
}
