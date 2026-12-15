import React from 'react';
import { COLOR_CHOICES, colorOf, swatches } from '../../labelColors';
import { countLetters, letterLimit } from '../../letters';
import type { DayLabel } from '../../types';
import type { CalendarCategoryConfig } from '../types/calendar';
import type { DayCustomization as OtherLabel } from '../../dayLabelChoices';

OtherLabelEditor.matches = function (category: CalendarCategoryConfig) {
  return category.id === '-1' || category.label === '기타';
};

// 저장된 값과 입력 중인 초안을 분리해 취소할 때 원본을 그대로 유지해요.
OtherLabelEditor.draft = function (day?: DayLabel): OtherLabel {
  return {
    customName: day?.customName ?? '',
    customColor: COLOR_CHOICES.find(c => c.name === day?.customColor)?.name ?? 'blue',
  };
};

const nameLimit = 10;
OtherLabelEditor.isValid = function (value: OtherLabel) {
  return Boolean(value.customName.trim()) && countLetters(value.customName) <= nameLimit
    && COLOR_CHOICES.some(c => c.name === value.customColor);
};

// 이름과 색으로 내 라벨을 새로 만들어요. 성공하면 새 라벨 번호를, 실패하면 보여 줄 까닭을 돌려줘요.
export type CreateLabel = (value: OtherLabel) => Promise<number | string>;

interface OtherLabelEditorProps {
  value: OtherLabel;
  onChange: (value: OtherLabel) => void;
  onCancel: () => void;
  onApply?: (value: OtherLabel) => void;
  onRemove?: () => void;
  onCreateLabel?: CreateLabel;
}

// 일정 창에서는 별도로 저장하지 않고, 상세 패널에서만 적용·해제 버튼을 제공해요.
export function OtherLabelEditor({ value, onChange, onCancel, onApply, onRemove, onCreateLabel }: OtherLabelEditorProps) {
  const [creating, setCreating] = React.useState(false);
  const [createError, setCreateError] = React.useState('');
  const id = React.useId();
  const { customName, customColor } = value;
  const name = customName.trim();
  const valid = OtherLabelEditor.isValid(value);
  const preview = colorOf(customColor);
  // 성공하면 부모가 이 칸을 닫아요. 실패하면 입력을 그대로 두고 까닭을 보여 줘요.
  async function create() {
    if (!onCreateLabel || creating) return;
    setCreating(true);
    setCreateError('');
    const result = await onCreateLabel({ customName: name, customColor });
    setCreating(false);
    if (typeof result === 'string') setCreateError(result);
  }
  const colorText = COLOR_CHOICES.find(c => c.name === customColor)?.text;
  return (
    <section aria-label="기타 라벨 편집" className="flex min-w-0 flex-col gap-2 rounded-md border border-light-outline-variant bg-light-surface-container-low p-3 text-light-on-surface dark:border-dark-outline-variant dark:bg-dark-surface-container dark:text-dark-on-surface">
      <div className="flex items-center justify-between gap-2">
        <label htmlFor={id} className="text-label-md">기타 라벨 이름 <span className="text-body-sm">(필수)</span></label>
        <span id={`${id}-count`} className="text-body-sm tabular-nums text-light-on-surface-variant dark:text-dark-on-surface-variant">{countLetters(customName)} / {nameLimit}자</span>
      </div>
      <input id={id} type="text" required autoComplete="off" placeholder="예: 자격증 시험" value={customName}
        {...letterLimit(customName, nameLimit, text => onChange({ ...value, customName: text }))}
        aria-invalid={!valid && Boolean(customName)} aria-describedby={`${id}-count ${id}-hint`}
        className="w-full min-w-0 bg-light-surface-container-lowest! text-light-on-surface! dark:bg-dark-surface! dark:text-dark-on-surface! dark:border-dark-outline! focus-visible:ring-2 focus-visible:ring-light-primary dark:focus-visible:ring-dark-primary" />
      <p id={`${id}-hint`} className="text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
        {customName && !name && <span role="alert" className="block text-light-error dark:text-dark-error">공백만으로는 저장할 수 없어요.</span>}
        이 날짜의 라벨 이름은 팀원에게 보이지 않아요.
      </p>
      <fieldset className="min-w-0">
        <legend className="text-label-md">라벨 색상 · {colorText}</legend>
        <div className="grid grid-cols-7">
          {COLOR_CHOICES.map(({ name: color, text }) => {
            const checked = color === customColor;
            return (
              <label key={color} title={text} className="relative flex min-h-11 cursor-pointer items-center justify-center rounded-full hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high">
                <input type="radio" name={`${id}-color`} value={color} aria-label={text} checked={checked}
                  onChange={() => onChange({ ...value, customColor: color })} className="peer sr-only" />
                <span aria-hidden="true" style={{ backgroundColor: swatches[color] }}
                  className={`grid size-6 place-items-center rounded-full outline-offset-2 peer-focus-visible:outline-2 peer-focus-visible:outline-current ${checked ? 'ring-2 ring-current ring-offset-2 dark:ring-offset-dark-surface-container' : ''}`}>
                  {checked && <svg width="16" height="16" viewBox="0 0 16 16" fill="none" stroke={color === 'yellow' || color === 'orange' ? '#171717' : '#fff'} strokeWidth="2.5" strokeLinecap="round" strokeLinejoin="round"><path d="m3 8 3 3 7-7" /></svg>}
                </span>
              </label>
            );
          })}
        </div>
      </fieldset>
      <div className="flex items-center justify-between gap-2 text-body-sm">
        <span className="shrink-0 text-light-on-surface-variant dark:text-dark-on-surface-variant">미리보기</span>
        <span className="flex min-w-0 items-center gap-1.5 rounded-full px-2.5 py-1 font-semibold" style={{ backgroundColor: preview.bg, color: preview.fg }}>
          <span aria-hidden="true" className="size-2 shrink-0 rounded-full" style={{ backgroundColor: swatches[customColor] }} />
          <span className="truncate">{name || '기타'}</span>
        </span>
      </div>
      {/* '적용'은 이 날짜에만 이름을 붙이고, 이 버튼은 라벨 목록에 남겨 다른 날짜와 일정에서도 쓰게 해요. */}
      {onCreateLabel && (
        <div className="flex flex-col gap-1 border-t border-light-outline-variant pt-2 dark:border-dark-outline-variant">
          <button type="button" disabled={!valid || name === '기타' || creating} onClick={create}
            className="min-h-11 self-start rounded-full border border-light-outline-variant px-4 text-label-md disabled:opacity-50 hover:bg-light-surface-container-high dark:border-dark-outline-variant dark:hover:bg-dark-surface-container-high">
            {creating ? '추가 중…' : '내 라벨로 추가'}
          </button>
          <p className="text-body-sm text-light-on-surface-variant dark:text-dark-on-surface-variant">
            라벨 목록에 저장해서 다른 날짜와 일정에도 계속 쓸 수 있어요.
          </p>
          {createError && <p role="alert" className="text-body-sm text-light-error dark:text-dark-error">{createError}</p>}
        </div>
      )}
      <div className="flex flex-wrap items-center justify-end gap-1.5 border-t border-light-outline-variant pt-1 text-label-md dark:border-dark-outline-variant">
        {onRemove && <button type="button" onClick={onRemove} className="mr-auto min-h-11 text-light-error dark:text-dark-error">기타 해제</button>}
        {!onApply && <span className="mr-auto text-body-sm">일정 저장 시 적용돼요.</span>}
        <button type="button" onClick={onCancel} className="min-h-11 rounded-full px-3 hover:bg-light-surface-container-high dark:hover:bg-dark-surface-container-high">{onApply ? '취소' : '편집 취소'}</button>
        {onApply && <button type="button" disabled={!valid} onClick={() => onApply({ customName: name, customColor })}
          className="min-h-11 rounded-full bg-light-ink px-4 text-light-on-ink disabled:opacity-50 dark:bg-dark-ink dark:text-dark-on-ink">적용</button>}
      </div>
    </section>
  );
}
