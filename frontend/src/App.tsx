import { QueryClientProvider } from '@tanstack/react-query'
import { Realtime, useRealtime } from './realtime'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router'
import { useEffect } from 'react'
import { Shell } from './app/Shell'
import { Theme } from './app/Theme'
import { Portfolios, PortfolioDetail } from './features/portfolios/Portfolios'
import { Trade, Orders, OrderDetail } from './features/orders/Orders'
import { Account } from './features/auth/Account'
import { Page } from './shared/UI'

import { client, useSession } from './features/auth/session'

import { Toaster } from 'sonner'
import './shared/notifications.css'
import { clearOrderNotifications } from './features/orders/orderNotifications'

function Pages() {
  const { pathname, search, state } = useLocation()
  const { username } = useSession()
  const connection = useRealtime()
  useEffect(() => {
    if (!username) clearOrderNotifications()
  }, [username])
  const from = state?.from
  const destination = typeof from === 'string' && /^\/(portfolios|orders|trade)(\/|\?|$)/.test(from) ? from : '/portfolios'
  useEffect(() => {
    const heading = document.querySelector('h1')
    document.title = heading ? heading.textContent + ' · TradeBrim' : 'TradeBrim'
    heading?.focus({ preventScroll: true })
    window.scrollTo(0, 0)
  }, [pathname])

  return (
    <Routes>
      <Route path="/" element={<Navigate to="/portfolios" replace />} />
      <Route element={username ? <Realtime.Provider value={connection}><Shell /></Realtime.Provider> : <Navigate replace to="/login" state={{ from: pathname + search }} />}>
        <Route path="portfolios" element={<Portfolios />} />
        <Route path="portfolios/:portfolioId" element={<PortfolioDetail />} />
        <Route path="orders" element={<Orders />} />
        <Route path="orders/:orderId" element={<OrderDetail />} />
        <Route path="trade" element={<Trade />} />
        <Route path="*" element={<Page title="Page unavailable" back="/portfolios" />} />
      </Route>
      <Route path="/login" element={username ? <Navigate replace to={destination} /> : <Account key="login" />} />
      <Route path="/register" element={username ? <Navigate replace to={destination} /> : <Account key="register" register />} />
    </Routes>
  )
}

export default function App() {
  return (
    <BrowserRouter>
      <QueryClientProvider client={client}>
        <Theme>
          <Pages />
          <Toaster position="top-right" closeButton duration={5000} gap={12}
            toastOptions={{ className: 'notification' }} />
        </Theme>
      </QueryClientProvider>
    </BrowserRouter>
  )
}
