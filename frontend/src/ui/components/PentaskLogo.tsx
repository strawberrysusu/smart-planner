// 이 파일 한눈에 보기: PentaskLogo.tsx
// 윗줄(TopBar.tsx)과 옆 메뉴(SidebarContent.tsx)의 오각형과 체크 표시를 그려요.
// 그림을 좌표와 선으로 설명하는 SVG를 써서 크기가 달라져도 같은 모양을 그릴 수 있어요.
// 예를 들어 <PentaskLogo className="w-4 h-4" />는 이 그림에 너비·높이 꾸밈을 넘기는 태그예요.

import React from 'react';
import type { AppSection } from '../types/calendar';
import { tr } from '../../i18n';

// ?가 붙은 className은 생략해도 돼요. 값을 주지 않으면 아래 함수에서 기본 크기를 써요.
interface PentaskLogoProps {
  className?: string;
}

// React.FC는 화면의 한 조각을 만드는 함수예요. 24×24 좌표 안에서 그린 뒤 실제 표시 크기에 맞춰요.
// 좌표는 왼쪽 위가 원점이고 오른쪽이 x 증가, 아래쪽이 y 증가예요. 장식 그림이라 aria-hidden으로 읽기를 건너뛰어요.
export const PentaskLogo: React.FC<PentaskLogoProps> = ({ className = 'w-4 h-4' }) => {
  return (
    <svg
      viewBox="0 0 24 24"
      fill="none"
      aria-hidden="true"
      className={className}
    >
      {/* polygon은 다섯 꼭짓점을 순서대로 잇고 처음으로 돌아가요. fill은 비워 두고 선은 주변 글자색(currentColor)을 따라가요. */}
      <polygon
        points="12,2.5 21,9.2 17.5,20 6.5,20 3,9.2"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinejoin="round"
      />
      {/* M으로 펜을 시작점에 놓고 L로 두 번 직선을 이어요. 내려갔다가 길게 올라가는 초록 체크가 돼요. */}
      <path
        d="M8.5 12.2L11 14.7L15.8 9.6"
        stroke="#6DB89C"
        strokeWidth="2.2"
        strokeLinecap="round"
        strokeLinejoin="round"
      />
    </svg>
  );
};

interface PentaskHomeButtonProps {
  activeSection: AppSection;
  onClick: () => void;
  inDrawer?: boolean;
}

// 마크와 브랜드 글자를 한 버튼으로 묶어요. 작은 화면의 날짜 제목은 버튼 밖에 둬요.
export function PentaskHomeButton({ activeSection, onClick, inDrawer = false }: PentaskHomeButtonProps) {
  const isCalendar = activeSection === 'calendar';
  return (
    <button
      type="button"
      aria-label={isCalendar ? tr('펜타스크 홈으로 새로고침') : tr('펜타스크 캘린더로 돌아가기')}
      title={isCalendar ? tr('새로고침하여 오늘 날짜로 이동') : tr('캘린더로 돌아가기')}
      onClick={onClick}
      className="inline-flex min-h-10 items-center gap-2 shrink-0 -mx-1.5 px-1.5 rounded-lg cursor-pointer text-light-on-surface dark:text-dark-on-surface hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high focus-visible:outline-2 focus-visible:outline-offset-2 active:scale-[0.97] transition-colors"
    >
      <span className={`w-7 h-7 rounded-md bg-light-ink dark:bg-dark-ink text-light-on-ink dark:text-dark-on-ink flex items-center justify-center ${inDrawer ? '' : 'md:w-8 md:h-8 lg:w-9 lg:h-9 shadow-xs'}`}>
        <PentaskLogo className={inDrawer ? 'w-4 h-4' : 'w-4 h-4 md:w-[18px] md:h-[18px] lg:w-5 lg:h-5'} />
      </span>
      <span className={`font-headline text-headline-md tracking-tight whitespace-nowrap ${inDrawer ? '' : 'hidden lg:inline'}`}>
        pentask
      </span>
    </button>
  );
}
