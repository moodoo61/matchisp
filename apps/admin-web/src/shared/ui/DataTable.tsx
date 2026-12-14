'use client';

import type { ReactNode } from 'react';

export type Column<T> = {
  key: string;
  header: string;
  render: (row: T) => ReactNode;
  className?: string;
  /** إخفاء العمود على الشاشات الضيقة */
  hideOnMobile?: boolean;
};

type Props<T> = {
  columns: Column<T>[];
  rows: T[];
  rowKey: (row: T) => string;
  emptyText?: string;
  /** جداول مضغوطة (صفحة الدخول وغيرها) */
  compact?: boolean;
};

function colClass<T>(col: Column<T>) {
  const parts = [
    col.className,
    col.hideOnMobile ? 'col-hide-sm' : null,
  ].filter(Boolean);
  return parts.length ? parts.join(' ') : undefined;
}

export function DataTable<T>({
  columns,
  rows,
  rowKey,
  emptyText = 'لا توجد عناصر',
  compact = false,
}: Props<T>) {
  if (!rows.length) {
    return <p className="table-empty">{emptyText}</p>;
  }

  return (
    <div className={`table-wrap${compact ? ' table-wrap-compact' : ''}`}>
      <table className={`table${compact ? ' table-compact' : ''}`}>
        <thead>
          <tr>
            {columns.map((col) => (
              <th key={col.key} className={colClass(col)}>
                {col.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.map((row) => (
            <tr key={rowKey(row)}>
              {columns.map((col) => (
                <td key={col.key} className={colClass(col)}>
                  {col.render(row)}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
