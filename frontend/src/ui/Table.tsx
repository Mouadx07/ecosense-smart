import type { ReactNode } from 'react'
import './Table.css'

export interface Column<T> {
  key: string
  header: ReactNode
  render: (row: T) => ReactNode
  /** Right-aligned mono figures. */
  numeric?: boolean
  width?: string
}

interface TableProps<T> {
  columns: Column<T>[]
  rows: T[]
  rowKey: (row: T) => string
  selectedKey?: string
  onRowClick?: (row: T) => void
  empty?: ReactNode
  label?: string
}

export function Table<T>({ columns, rows, rowKey, selectedKey, onRowClick, empty, label }: TableProps<T>) {
  return (
    <div className="table-wrap">
      <table className="table" aria-label={label}>
        <thead>
          <tr>
            {columns.map((column) => (
              <th key={column.key} className={column.numeric ? 'table__num' : undefined} style={{ width: column.width }}>
                {column.header}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {rows.length === 0 ? (
            <tr>
              <td className="table__empty" colSpan={columns.length}>
                {empty ?? 'Aucune donnée'}
              </td>
            </tr>
          ) : (
            rows.map((row) => {
              const key = rowKey(row)
              const classes = [key === selectedKey && 'table__row--selected', onRowClick && 'table__row--clickable']
              return (
                <tr
                  key={key}
                  className={classes.filter(Boolean).join(' ') || undefined}
                  aria-selected={selectedKey !== undefined ? key === selectedKey : undefined}
                  onClick={onRowClick ? () => onRowClick(row) : undefined}
                >
                  {columns.map((column) => (
                    <td key={column.key} className={column.numeric ? 'table__num' : undefined}>
                      {column.render(row)}
                    </td>
                  ))}
                </tr>
              )
            })
          )}
        </tbody>
      </table>
    </div>
  )
}
