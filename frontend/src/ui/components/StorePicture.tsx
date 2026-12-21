import { PIC } from './picturePalette'

// 상점으로 가는 버튼의 아이콘: 줄무늬 차양이 있는 가게. 왼쪽 메뉴에서 써서, 상점 화면의 큰 그림 파일과 따로 둬요.
export const StorePicture = ({ className }: { className?: string }) => (
  <svg viewBox="0 0 32 32" className={className} aria-hidden="true">
    <g stroke={PIC.line} strokeWidth="1.6" strokeLinejoin="round">
      <path d="M6 14H26V27H6z" fill={PIC.amberPale} />
      <path d="M9 18H15V27H9z" fill={PIC.amber} />
      <path d="M18 18H23.5V23H18z" fill={PIC.blueLight} />
      <path d="M6.5 5H25.5L29 13Q29 16 26 16T22.5 13.5Q22 16 19.2 16T16 13.5Q15.5 16 12.8 16T9.5 13.5Q9 16 6 16T3 13z" fill={PIC.paper} />
    </g>
    <path d="M11.2 5.8H14.3L12.8 15.2Q10.5 15.2 9.6 13zM20.8 5.8H25L28.2 13Q27.8 15.2 26 15.2T22.6 13z" fill={PIC.red} />
  </svg>
)
