import { BriefcaseBusiness, ChartCandlestick, ClipboardList, LogOut, PanelLeft } from 'lucide-react'
import { Link, NavLink, Outlet } from 'react-router'
import { useState } from 'react'
import { Brand, ThemePicker } from './Theme'
import './shell.css'

const navigation = [
  { to: '/portfolios', label: 'Portfolios', icon: BriefcaseBusiness },
  { to: '/trade', label: 'Trade', icon: ChartCandlestick },
  { to: '/orders', label: 'Orders', icon: ClipboardList },
]

import { logout, useSession } from '../features/auth/session'

export function Shell() {
  const { username } = useSession()
  const [compact, setCompact] = useState(false)
  const [symbol, selectSymbol] = useState('')
  return (
    <div className={compact ? 'shell compact' : 'shell'}>
      <a href="#main" className="skip">Skip to content</a>
      <aside>
        <Link className="home" to="/portfolios" aria-label="TradeBrim portfolios">
          <Brand />
          <img className="monogram" src="/favicon.svg" alt="" />
        </Link>
        <nav aria-label="Main">
          {navigation.map(({ to, label, icon: Icon }) => (
            <NavLink key={to} to={to} title={label} aria-label={label}>
              <Icon size={19} /> <span>{label}</span>
            </NavLink>
          ))}
        </nav>
        <div className="appearance"><span>Appearance</span><ThemePicker /></div>
        <div className="account-actions">
          <strong title={username}>{username}</strong>
          <button className="signin" aria-label="Sign out" title="Sign out" onClick={() => logout()}>
            <LogOut size={16} /><span>Sign out</span>
          </button>
        </div>
        <button className="collapse" aria-label="Toggle sidebar" aria-expanded={!compact}
          onClick={() => setCompact(!compact)}><PanelLeft size={18} /></button>
      </aside>
      <div className="workspace">
        <main id="main"><Outlet context={{ symbol, selectSymbol }} /></main>
      </div>
    </div>
  )
}

