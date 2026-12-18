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

function encodePhoto(canvas: HTMLCanvasElement, type: string): string {
  const fallback = type === 'image/png' ? 'image/png' : 'image/jpeg'
  for (const format of ['image/webp', fallback]) {
    let url: string
    try {
      url = canvas.toDataURL(format, 0.8)
    } catch {
      continue
    }
    const prefix = `data:${format};base64,`
    if (url.startsWith(prefix) && url.length > prefix.length) return url
  }
  throw new Error('Photo encoding failed')
}

export function photoHints(width: number, height: number) {
  const ratio = width / height
  return { small: width < 1200, suggestFit: ratio < 0.6 || ratio > 2.2 }
}

export async function resizePhoto(file: File, onSize?: (hints: ReturnType<typeof photoHints>) => void): Promise<string> {
  if (!file.type.startsWith('image/') || !file.size) throw new Error('Invalid photo')
  if (file.size > 20 * 1024 * 1024) throw new Error('Photo exceeds 20 MB')
  const image = await decodePhoto(file)
  try {
    const width = 'naturalWidth' in image ? image.naturalWidth : image.width
    const height = 'naturalHeight' in image ? image.naturalHeight : image.height
    if (!width || !height || width * height > 40_000_000) throw new Error('Invalid photo dimensions')
    onSize?.(photoHints(width, height))
    const scale = Math.min(1, 1600 / Math.max(width, height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(width * scale))
    canvas.height = Math.max(1, Math.round(height * scale))
    const ctx = canvas.getContext('2d')
    if (!ctx) throw new Error('Canvas unavailable')
    ctx.drawImage(image, 0, 0, canvas.width, canvas.height)
    return encodePhoto(canvas, file.type)
  } finally {
    if ('close' in image) image.close()
  }
}
