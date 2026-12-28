import { createContext, useContext, useEffect, useState, type ReactNode } from 'react'
import { Monitor, Moon, Sun } from 'lucide-react'
import darkLogo from '../assets/branding/tradebrim-logo-dark.svg'
import lightLogo from '../assets/branding/tradebrim-logo.svg'

const modes = { Dark: Moon, Light: Sun, System: Monitor }
type Mode = keyof typeof modes
const preference = 'tradebrim.theme'

function initialMode(): Mode {
  try {
    const saved = localStorage.getItem(preference)
    if (saved === 'Light' || saved === 'System') return saved
  } catch {
    // Storage can be disabled in private browsing.
  }
  return 'Dark'
}

const Appearance = createContext({ mode: 'Dark' as Mode, choose: (_mode: Mode) => {} })

export function Theme({ children }: { children: ReactNode }) {
  const [mode, choose] = useState(initialMode)
  useEffect(() => {
    try {
      localStorage.setItem(preference, mode)
    } catch {
      // Continue with the in-memory preference.
    }
  }, [mode])
  return (
    <Appearance.Provider value={{ mode, choose }}>
      <div className="theme" data-theme={mode}>{children}</div>
    </Appearance.Provider>
  )
}

export function ThemePicker() {
  const { mode, choose } = useContext(Appearance)
  const Current = modes[mode]
  return (
    <div role="group" aria-label="Appearance" className="themes">
      <label className="theme-select">
        <Current size={18} />
        <select aria-label="Theme" value={mode} onChange={event => choose(event.target.value as Mode)}>
          {Object.keys(modes).map(name => <option key={name}>{name}</option>)}
        </select>
      </label>
      {Object.entries(modes).map(([name, Icon]) => (
        <button key={name} title={name} aria-label={name + ' theme'}
          aria-pressed={name === mode} onClick={() => choose(name as Mode)}>
          <Icon size={17} />
        </button>
      ))}
    </div>
  )
}

export function Brand() {
  return (
    <span className="brand">
      <img className="dark" src={darkLogo} alt="TradeBrim" />
      <img className="light" src={lightLogo} alt="TradeBrim" />
    </span>
  )
}
