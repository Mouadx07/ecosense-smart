import './Toggle.css'

interface ToggleProps {
  checked: boolean
  onChange: (checked: boolean) => void
  label: string
  disabled?: boolean
}

/** Compact on/off switch; the label is read by screen readers only. */
export function Toggle({ checked, onChange, label, disabled }: ToggleProps) {
  return (
    <label className="toggle" onClick={(event) => event.stopPropagation()}>
      <input
        type="checkbox"
        role="switch"
        className="toggle__input"
        checked={checked}
        disabled={disabled}
        aria-label={label}
        onChange={(event) => onChange(event.target.checked)}
      />
      <span className="toggle__track" aria-hidden>
        <span className="toggle__knob" />
      </span>
    </label>
  )
}
