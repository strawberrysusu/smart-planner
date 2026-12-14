import { useRef, type KeyboardEvent, type SyntheticEvent } from 'react'
import { fitLetters } from './letters'

export function useNicknameInput(initial = '') {
  const input = useRef<HTMLInputElement>(null)
  const committed = useRef(initial)
  const composing = useRef<'started' | 'input' | null>(null)
  const confirming = useRef(false)

  function commit(box: HTMLInputElement) {
    const { text, caret } = fitLetters(committed.current, box.value, 20)
    if (caret !== null) {
      box.value = text
      box.setSelectionRange(caret, caret)
    }
    committed.current = text
    return text
  }

  function finish(event: SyntheticEvent<HTMLInputElement>) {
    composing.current = null
    commit(event.currentTarget)
  }

  function onInput(event: SyntheticEvent<HTMLInputElement>) {
    if (composing.current === 'started') return
    if ((event.nativeEvent as InputEvent).isComposing) {
      composing.current = 'input'
      return
    }
    finish(event)
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    confirming.current = event.key === 'Enter' &&
      (composing.current !== null || event.nativeEvent.isComposing || event.keyCode === 229)
  }

  function read() {
    if (!input.current || composing.current || confirming.current) return null
    return commit(input.current)
  }

  function acceptSaved(sent: string, saved: string) {
    const box = input.current
    if (!box || composing.current || box.value !== sent || saved === sent) return
    box.value = saved
    committed.current = saved
  }

  return {
    read,
    acceptSaved,
    props: {
      ref: input,
      defaultValue: initial,
      translate: 'no' as const,
      autoComplete: 'nickname',
      autoCapitalize: 'none',
      spellCheck: false,
      onCompositionStart: () => { composing.current = 'started' },
      onCompositionEnd: finish,
      onInput,
      onKeyDown,
      onKeyUp: () => { confirming.current = false },
      onBlur: () => {
        confirming.current = false
        if (composing.current) composing.current = 'input'
      },
    },
  }
}
