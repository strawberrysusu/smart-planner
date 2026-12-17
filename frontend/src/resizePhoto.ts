export async function resizePhoto(file: File): Promise<string> {
  if (file.size > 20 * 1024 * 1024) throw new Error('Photo exceeds 20 MB')
  const bitmap = await createImageBitmap(file)
  try {
    const { width, height } = bitmap
    if (!width || !height || width * height > 40_000_000) throw new Error('Invalid photo dimensions')
    const scale = Math.min(1, 1600 / Math.max(width, height))
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(width * scale))
    canvas.height = Math.max(1, Math.round(height * scale))
    const ctx = canvas.getContext('2d')
    if (!ctx) throw new Error('Canvas unavailable')
    ctx.drawImage(bitmap, 0, 0, canvas.width, canvas.height)
    const url = canvas.toDataURL('image/webp', 0.8)
    if (!url.startsWith('data:image/webp;base64,')) throw new Error('WebP encoding failed')
    return url
  } finally {
    bitmap.close()
  }
}
