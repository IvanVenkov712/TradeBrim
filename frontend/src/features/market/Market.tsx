import { parse } from 'lossless-json'
import { Realtime } from '../../realtime'
import { lazy, Suspense, useContext, useEffect, useRef, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { useOutletContext } from 'react-router'
import { ChevronLeft, ChevronRight, RefreshCw, Search } from 'lucide-react'
import Big from 'big.js'
import { api, client } from '../auth/session'
import { Ticket } from '../orders/Ticket'
import { newer, timestamp, type Instrument, type Quote } from './quote'
import './market.css'

const PriceChart = lazy(() => import('./PriceChart'))

type Snapshot = { source: string; status: string; quotes: Instrument[] }

const marketKey = ['market', 'assets']

async function snapshot({ signal }: { signal: AbortSignal }): Promise<Snapshot> {
  const response = await api('market/assets', { signal: AbortSignal.any([signal, AbortSignal.timeout(10000)]) })
  if (!response.ok) throw new Error('Market data unavailable')
  const next: Snapshot = await response.json()
  const previous = client.getQueryData<Snapshot>(marketKey)
  const prices = new Map(previous?.quotes.map(q => [q.asset, q]))
  next.quotes = next.quotes.map(q => newer(prices.get(q.asset), q))
  return next
}

const statuses: Record<string, string> = {
  starting: 'Starting', running: 'Running', completed: 'Replay ended',
  disconnected: 'Disconnected', failed: 'Feed unavailable',
}

export function Market() {
  const { symbol, selectSymbol } = useOutletContext<{ symbol: string; selectSymbol: (asset: string) => void }>()
  const strip = useRef<HTMLDivElement>(null)
  const [search, setSearch] = useState('')
  const connection = useContext(Realtime)
  const market = useQuery({
    queryKey: marketKey,
    queryFn: snapshot,
    refetchInterval: query => connection && query.state.data?.quotes.length ? 60000 : 5000,
    retry: false,
  })
  const { data, isError, isFetching, dataUpdatedAt } = market
  const symbols = JSON.stringify(data?.quotes.map(q => q.asset) ?? [])
  useEffect(() => {
    if (!connection || symbols === '[]') return
    const assets: string[] = JSON.parse(symbols)
    const subscriptions = assets.map(asset => connection.subscribePrice(asset, body => {
      const quote = parse(body) as Quote
      if (quote.asset !== asset || !Number.isFinite(Date.parse(quote.timestamp))) return
      const update = { ...quote, price: String(quote.price) }
      client.setQueryData<Snapshot>(marketKey, current => current && ({
        ...current,
        quotes: current.quotes.map(q => q.asset === asset ? newer(q, update) : q),
      }))
    }))
    void client.invalidateQueries({ queryKey: marketKey })
    return () => {
      subscriptions.forEach(unsubscribe => unsubscribe())
    }
  }, [connection, symbols])
  const replay = data?.source === 'csv'
  const matches = data?.quotes.filter(q => q.asset.toLowerCase().includes(search.trim().toLowerCase()))
  const quote = symbol ? data?.quotes.find(q => q.asset === symbol) : data?.quotes[0]
  useEffect(() => {
    if (!symbol && quote) selectSymbol(quote.asset)
  }, [symbol, quote, selectSymbol])

  function choose(asset: string) {
    selectSymbol(asset)
    setSearch('')
  }

  useEffect(() => {
    const list = strip.current
    const active = list?.querySelector('[aria-pressed=true]')
    if (!list || !active) return
    const bounds = list.getBoundingClientRect()
    const item = active.getBoundingClientRect()
    if (item.left < bounds.left) list.scrollBy({ left: item.left - bounds.left })
    else if (item.right > bounds.right) list.scrollBy({ left: item.right - bounds.right })
  }, [quote?.asset, search])

  function scroll(direction: number) {
    if (strip.current) strip.current.scrollBy({ left: direction * strip.current.clientWidth })
  }

  return (
    <div className="trading">
      <section className="markets" aria-label="Market prices">
        <div className="market-tools">
          <label><Search size={16} /><input type="search" aria-label="Search by symbol" placeholder="Find symbol"
            onKeyDown={event => {
              if (event.key === 'Escape') setSearch('')
              if (event.key !== 'Enter' || event.nativeEvent.isComposing || !search.trim()) return
              const exact = matches?.find(q => q.asset.toLowerCase() === search.trim().toLowerCase())
              if (exact) choose(exact.asset)
              else if (matches?.length === 1) choose(matches[0].asset)
            }}
            value={search} onChange={event => setSearch(event.target.value)} /></label>
          <button aria-label="Previous symbols" onClick={() => scroll(-1)}><ChevronLeft size={18} /></button>
          <button aria-label="Next symbols" onClick={() => scroll(1)}><ChevronRight size={18} /></button>
        </div>
        <div className="symbols" ref={strip}>
          {market.isPending && <p role="status">Loading prices...</p>}
          {matches?.map(q => (
            <button key={q.asset} aria-pressed={quote?.asset === q.asset} onClick={() => choose(q.asset)}
              title={timestamp(new Date(q.timestamp)) + ' UTC'}>
              <strong>{q.asset}</strong><span>${new Big(q.price).toFixed(2)}</span>
            </button>
          ))}
          {data && !matches?.length && <p role="status">{data.quotes.length ? 'No matching symbols.' : 'No prices published yet.'}</p>}
        </div>
      </section>
      <section className="instrument" aria-label="Price chart">
        {quote ? (
          <Suspense fallback={<p className="empty" role="status">Loading chart...</p>}>
            <PriceChart key={quote.asset} quote={quote} />
          </Suspense>
        ) :
          <p className="empty" role="status">{market.isPending ? "Loading chart..." : isError ? 'Prices unavailable.' :
            symbol ? `No price for ${symbol}. Select another symbol or refresh.` : 'No quotes available.'}</p>}
        <div className="feed">
          {data && <span>{replay ? 'CSV replay' : 'Yahoo Finance'} &middot; {statuses[data.status] ?? 'Unknown feed status'}</span>}
          {isError && <span role="alert">Refresh failed. {data?.quotes.length ? 'Showing last known prices.' : ''}</span>}
          {data && !replay && <span>{quote && Math.abs(dataUpdatedAt - Date.parse(quote.timestamp)) > 60000 ? 'Check quote time' : 'Prices may be delayed'}</span>}
          <button disabled={isFetching} onClick={() => market.refetch()} aria-label="Refresh prices">
            <RefreshCw size={14} /> Refresh
          </button>
        </div>
      </section>
      <Ticket asset={quote?.asset ?? ''} price={quote?.price} />
    </div>
  )
}
