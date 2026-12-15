import { useTechView } from './techViewState'
import './TechSwitch.css'

/** « Vue technique » toggle, rendered for ADMIN only. */
export function TechSwitch() {
  const { enabled, available, setEnabled } = useTechView()
  if (!available) return null
  return (
    <label className="tech-switch" title="Affiche identifiants, latences et topics Kafka">
      <span>Vue technique</span>
      <input
        type="checkbox"
        role="switch"
        className="tech-switch__input"
        checked={enabled}
        onChange={(event) => setEnabled(event.target.checked)}
      />
      <span className="tech-switch__track" aria-hidden>
        <span className="tech-switch__knob" />
      </span>
    </label>
  )
}
