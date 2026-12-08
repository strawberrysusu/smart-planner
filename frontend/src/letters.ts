// 글자 수를 세는 도구. 서버의 common/Letters.java 와 같은 방법으로 센다 (tests/letters.test.ts).
// 자바스크립트의 text.length 는 이모지나 아주 드문 한자(예: 𠮷)를 2로 센다.
// [...text] 는 글자 하나(코드 포인트)씩 나누므로 이모지도 1로 센다. 그래서 화면의 "123 / 2000자"가 서버의 검사와 같다
export function countLetters(text: string) {
  return [...text].length
}
