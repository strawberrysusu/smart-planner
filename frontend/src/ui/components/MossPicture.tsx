import React from 'react';
import { PIC } from './picturePalette';

// 이끼풀 메뉴의 아이콘이에요. 이끼풀 화면의 그림(Kokedama.tsx)처럼 동그란 이끼 공에서 잎이 돋은 모양이에요.
// 작게 그려도 이끼가 보송보송해 보이게 둘레에 작은 동그라미를 둘러요.
const FLUFF = [
  [16, 11.4], [19.6, 12.2], [22.4, 14.5], [24, 17.6], [24, 21.2], [22.4, 24.4], [19.6, 26.6],
  [16, 27.4], [12.4, 26.6], [9.6, 24.4], [8, 21.2], [8, 17.6], [9.6, 14.5], [12.4, 12.2],
];

export const MossPicture: React.FC<{ className?: string }> = ({ className }) => (
  <svg viewBox="0 0 32 32" className={className} aria-hidden="true">
    <path d="M16 13V6.5" stroke={PIC.greenDeep} strokeWidth="1.6" strokeLinecap="round" />
    <path d="M16 8.5C12.4 9 9.6 7 8.8 3.2c4-.5 6.8 1.5 7.2 5.3z" fill={PIC.green} />
    <path d="M16 7.5c.2-3.7 2.8-6 7-5.9-.3 4-3 6.3-7 5.9z" fill={PIC.greenLight} />
    {FLUFF.map(([x, y], i) => <circle key={i} cx={x} cy={y} r="2.6" fill={y > 20 ? PIC.olive : PIC.greenLight} />)}
    <circle cx="16" cy="19.4" r="8.3" fill={PIC.greenLight} />
    <path d="M7.9 21.5a8.3 8.3 0 0 0 16.2 0c-2 3-4.8 4.2-8.1 4.2s-6.1-1.2-8.1-4.2z" fill={PIC.green} />
    <g fill="none" strokeWidth="1.3" strokeLinecap="round">
      <path d="M11 16.5q.9-2 1.8 0q.9-2 1.8 0M16.8 14.6q.9-2 1.8 0q.9-2 1.8 0M15 20.6q.9-2 1.8 0q.9-2 1.8 0" stroke={PIC.greenPale} />
      <path d="M19.7 18.7q.9-2 1.8 0M10.2 21.2q.9-2 1.8 0M13.4 24.3q.9-2 1.8 0q.9-2 1.8 0" stroke={PIC.greenDeep} />
    </g>
  </svg>
);
