import { useState } from 'react'

function initialSnow() {
  const winter = [11, 0, 1].includes(new Date().getMonth())
  try {
    const saved = localStorage.getItem('roulette.snow')
    return saved === null ? winter : saved === 'on'
  } catch { return winter }
}

export function useRouletteSnow(): [boolean, () => void] {
  const [snow, setSnow] = useState(initialSnow)

  function toggleSnow() {
    const next = !snow
    setSnow(next)
    try { localStorage.setItem('roulette.snow', next ? 'on' : 'off') } catch { return }
  }

  return [snow, toggleSnow]
}
