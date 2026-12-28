import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router'
import { useEffect } from 'react'
import { Shell } from './app/Shell'
import { Theme } from './app/Theme'
import { Portfolios, PortfolioDetail } from './features/portfolios/Portfolios'
import { Trade, Orders, OrderDetail } from './features/orders/Orders'
import { Account } from './features/auth/Account'
import { Page } from './shared/UI'

const client = new QueryClient({ defaultOptions: { mutations: { retry: false } } })

function Pages() {
  const { pathname } = useLocation()
  useEffect(() => {
    const heading = document.querySelector('h1')
    document.title = heading ? heading.textContent + ' · TradeBrim' : 'TradeBrim'
    heading?.focus({ preventScroll: true })
    window.scrollTo(0, 0)
  }, [pathname])

  return (
    <Routes>
      <Route path="/" element={<Navigate to="/portfolios" replace />} />
      <Route element={<Shell />}>
        <Route path="portfolios" element={<Portfolios />} />
        <Route path="portfolios/:portfolioId" element={<PortfolioDetail />} />
        <Route path="orders" element={<Orders />} />
        <Route path="orders/:orderId" element={<OrderDetail />} />
        <Route path="trade" element={<Trade />} />
        <Route path="*" element={<Page title="Page unavailable" back="/portfolios" />} />
      </Route>
      <Route path="/login" element={<Account />} />
      <Route path="/register" element={<Account register />} />
    </Routes>
  )
}

export default function App() {
  return (
    <BrowserRouter>
      <QueryClientProvider client={client}>
        <Theme><Pages /></Theme>
      </QueryClientProvider>
    </BrowserRouter>
  )
}
