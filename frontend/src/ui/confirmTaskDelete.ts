import { tr } from '../i18n'
import { confirmDialog } from './confirmDialog'

export function confirmTaskDelete(title: string): Promise<boolean> {
  return confirmDialog({
    message: tr('‘{0}’ 할 일을 지울까요?\n지운 할 일은 되돌릴 수 없어요.', title),
    confirmLabel: tr('삭제'),
    cancelLabel: tr('취소'),
    danger: true,
  })
}
