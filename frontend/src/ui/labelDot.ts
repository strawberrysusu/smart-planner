// 회색 라벨의 원래 색은 배경과 거의 같아 작은 점에서는 보이지 않는다. 일정에 쓰는 회색으로 바꾼다.
export function labelDot(swatchClass: string): string {
  return swatchClass?.includes('surface-container-highest') ? 'bg-[#697386]' : swatchClass;
}
