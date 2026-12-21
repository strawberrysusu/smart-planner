async function decodePhoto(file: File): Promise<ImageBitmap | HTMLImageElement> {
  if (typeof createImageBitmap === 'function') {
    try {
      return await createImageBitmap(file)
    } catch {
      // Some browsers support more formats through Image than createImageBitmap.
    }
  }
  const image = new Image()
  const url = URL.createObjectURL(file)
  try {
    await new Promise<void>((resolve, reject) => {
      image.onload = () => resolve()
      image.onerror = () => reject(new Error('Photo decoding failed'))
      image.src = url
    })
    return image
  } finally {
    image.onload = image.onerror = null
    URL.revokeObjectURL(url)
  }
}

function encodePhoto(canvas: HTMLCanvasElement, type: string): string | number {
  const fallback = type === 'image/png' ? 'image/png' : 'image/jpeg'
  for (const format of ['image/webp', fallback]) {
    const prefix = `data:${format};base64,`
    let bytes = 0
    for (const quality of format === 'image/png' ? [1] : [0.85, 0.78, 0.7]) {
      let url: string
      try {
        url = canvas.toDataURL(format, quality)
      } catch {
        break
      }
      if (!url.startsWith(prefix) || url.length <= prefix.length) break
      bytes = url.length + 28 // Data URL + AES-GCM IV and tag
      if (bytes <= 800_000) return url
    }
    if (bytes) return Math.min(0.8, Math.sqrt(800_000 / bytes))
  }
  return 0.8
}

export function photoLongEdge(width: number, height: number, screenWidth: number, screenHeight: number, dpr: number) {
  const pixels = Math.ceil(Math.max(screenWidth, screenHeight) * dpr)
  return Math.min(Math.max(width, height), 2560, Math.max(1600, pixels))
}

export function photoHints(width: number, height: number) {
  const ratio = width / height
  return { small: width < 1200, suggestFit: ratio < 0.6 || ratio > 2.2 }
}

export function savedPhotoHints(width: number, height: number, gridWidth: number, gridHeight: number, dpr: number) {
  if (!gridWidth || !gridHeight) return { ...photoHints(width, height), width, height }
  const ratio = (width / height) / (gridWidth / gridHeight)
  return {
    width, height,
    small: width < gridWidth * dpr || height < gridHeight * dpr,
    suggestFit: Math.min(ratio, 1 / ratio) < 0.75,
  }
}

export async function resizePhoto(file: File, onSize?: (hints: ReturnType<typeof savedPhotoHints>) => void): Promise<string> {
  if (!file.type.startsWith('image/') || !file.size) throw new Error('Invalid photo')
  if (file.size > 20 * 1024 * 1024) throw new Error('Photo exceeds 20 MB')
  const image = await decodePhoto(file)
  try {
    const width = 'naturalWidth' in image ? image.naturalWidth : image.width
    const height = 'naturalHeight' in image ? image.naturalHeight : image.height
    if (!width || !height || width * height > 40_000_000) throw new Error('Invalid photo dimensions')
    const grid = document.querySelector?.('.month-with-add')
    const target = photoLongEdge(width, height,
      Math.max(globalThis.screen?.width || 0, grid?.clientWidth || 0),
      Math.max(globalThis.screen?.height || 0, grid?.clientHeight || 0), globalThis.devicePixelRatio || 1)
    let edge = target
    while (true) {
      let reduction = 0.8
      const scale = edge / Math.max(width, height)
      const canvas = document.createElement('canvas')
      try {
        canvas.width = Math.max(1, Math.round(width * scale))
        canvas.height = Math.max(1, Math.round(height * scale))
        const ctx = canvas.getContext('2d')
        if (ctx) {
          ctx.drawImage(image, 0, 0, canvas.width, canvas.height)
          const result = encodePhoto(canvas, file.type)
          if (typeof result === 'string') {
            onSize?.(savedPhotoHints(canvas.width, canvas.height, grid?.clientWidth || 0,
              grid?.clientHeight || 0, globalThis.devicePixelRatio || 1))
            return result
          }
          reduction = result
        }
      } catch {
        // Some devices reject large canvas allocations or draws.
      } finally {
        canvas.width = 0
      }
      if (edge <= 320) break
      edge = Math.max(320, Math.floor(edge * reduction))
    }
    throw new Error('Photo encoding failed')
  } finally {
    if ('close' in image) image.close()
  }
}
