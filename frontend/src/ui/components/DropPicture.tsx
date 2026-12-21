// 이슬을 나타내는 물방울 그림. 상점의 가격과 위쪽 이슬 버튼에서 함께 쓴다.
export const DropPicture = ({ className }: { className?: string }) => (
  <svg viewBox="0 0 32 32" className={className} aria-hidden="true">
    <path d="M16 3.5C20.5 10 24.5 14.5 24.5 19.6A8.5 8.5 0 0 1 7.5 19.6C7.5 14.5 11.5 10 16 3.5z" fill="#8fd0ee" stroke="#2f6f8f" strokeWidth="1.5" strokeLinejoin="round" />
    <path d="M21.6 20.2A5.8 5.8 0 0 1 15 25.6" fill="none" stroke="#5aaed3" strokeWidth="1.6" strokeLinecap="round" />
    <path d="M12.4 18.4q.1-3.4 2.6-6.6" fill="none" stroke="#ffffff" strokeWidth="1.7" strokeLinecap="round" />
    <circle cx="12.4" cy="21" r=".95" fill="#ffffff" />
  </svg>
)
