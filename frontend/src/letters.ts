export function countLetters(text: string) {
  return [...text].length
}

export function fitLetters(before: string, next: string, max: number): { text: string; caret: number | null } {
  const nextChars = [...next]
  if (nextChars.length <= max) {
    return { text: next, caret: null }
  }
  const beforeChars = [...before]
  let head = 0
  while (head < beforeChars.length && head < nextChars.length && beforeChars[head] === nextChars[head]) {
    head++
  }
  let tail = 0
  while (
    tail < beforeChars.length - head &&
    tail < nextChars.length - head &&
    beforeChars[beforeChars.length - 1 - tail] === nextChars[nextChars.length - 1 - tail]
  ) {
    tail++
  }
  const room = Math.max(0, max - head - tail)
  const kept = nextChars.slice(0, head).concat(nextChars.slice(head, nextChars.length - tail).slice(0, room))
  const caret = kept.join('').length
  return { text: kept.concat(nextChars.slice(nextChars.length - tail)).join(''), caret }
}

type TextBox = {
  value: string
  setSelectionRange(start: number, end: number): void
}

const composeStart = new WeakMap<object, string>()

export function letterLimit(value: string, max: number, onValue: (text: string) => void) {
  function fit(box: TextBox, before: string) {
    const fitted = fitLetters(before, box.value, max)
    if (fitted.caret !== null) {
      box.value = fitted.text
      box.setSelectionRange(fitted.caret, fitted.caret)
    }
    onValue(fitted.text)
  }
  return {
    onCompositionStart: (event: { currentTarget: TextBox }) => {
      composeStart.set(event.currentTarget, value)
    },
    onChange: (event: { currentTarget: TextBox; nativeEvent: object }) => {
      const box = event.currentTarget
      const native = event.nativeEvent
      if ('isComposing' in native && native.isComposing === true) {
        onValue(box.value)
        return
      }
      composeStart.delete(box)
      fit(box, value)
    },
    onCompositionEnd: (event: { currentTarget: TextBox }) => {
      const box = event.currentTarget
      const before = composeStart.get(box) ?? value
      composeStart.delete(box)
      fit(box, before)
    },
  }
}
