import React from 'react';

interface PentaskLogoProps {
  className?: string;
}

export const PentaskLogo: React.FC<PentaskLogoProps> = ({ className = 'w-4 h-4' }) => {
  return (
    <svg
      viewBox="0 0 24 24"
      fill="none"
      aria-hidden="true"
      className={className}
    >
      <polygon
        points="12,2.5 21,9.2 17.5,20 6.5,20 3,9.2"
        stroke="currentColor"
        strokeWidth="2"
        strokeLinejoin="round"
      />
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
