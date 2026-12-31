import { parse } from 'lossless-json'
import { Realtime } from '../../realtime'
import { useContext, useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import { RefreshCw } from 'lucide-react'
import Big from 'big.js'
import { api, client } from '../auth/session'
import { Panel } from '../../shared/UI'
import './market.css'

type Quote = { asset: string; price: string; timestamp: string }
type Snapshot = { source: string; status: string; quotes: Quote[] }

const marketKey = ['market', 'assets']

function newer(previous: Quote | undefined, incoming: Quote) {
  return previous && Date.parse(previous.timestamp) > Date.parse(incoming.timestamp) ? previous : incoming
}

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

function timestamp(date: Date) {
  return date.toLocaleString('en-US', { timeZone: 'UTC', dateStyle: 'medium', timeStyle: 'medium' })
}

export function Market({ selected, select }: { selected: string; select: (asset: string) => void }) {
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
    if (!connection?.socket.connected || symbols === '[]') return
    const assets: string[] = JSON.parse(symbols)
    const subscriptions = assets.map(asset => connection.socket.subscribe('/topic/prices/' + asset, message => {
      const quote = parse(message.body) as Quote
      if (quote.asset !== asset || !Number.isFinite(Date.parse(quote.timestamp))) return
      const update = { ...quote, price: String(quote.price) }
      client.setQueryData<Snapshot>(marketKey, current => current && ({
        ...current,
        quotes: current.quotes.map(q => q.asset === asset ? newer(q, update) : q),
      }))
    }))
    void client.invalidateQueries({ queryKey: marketKey })
    return () => {
      if (connection.socket.connected) subscriptions.forEach(subscription => subscription.unsubscribe())
    }
  }, [connection, symbols])
  const replay = data?.source === 'csv'
  const matches = data?.quotes.filter(q => q.asset.toLowerCase().includes(search.trim().toLowerCase()))
  const refresh = <button className="quote-refresh" disabled={isFetching} onClick={() => market.refetch()}>
    <RefreshCw size={15} /> Refresh
  </button>

  return (
    <Panel title="Market data" action={refresh}>
      <div className="quotes">
        {market.isPending && <p role="status">Loading prices…</p>}
        {isError && <p role="alert">Update failed. {data ? 'Showing the last successful snapshot.' : 'Prices unavailable.'}</p>}
        {data && <>
          <div className="row">
            <strong>{replay ? 'CSV replay' : 'Yahoo Finance'}</strong>
            <span>{isError ? 'Offline' : statuses[data.status] ?? 'Unknown feed status'}</span>
          </div>
          <p>Last checked {timestamp(new Date(dataUpdatedAt))} UTC</p>
          <input type="search" aria-label="Search by symbol" placeholder="Search by symbol"
            value={search} onChange={event => setSearch(event.target.value)} />
          {matches?.length ? (
            <table>
              <thead><tr><th>Asset</th><th>Last price (USD)</th><th>Source time (UTC)</th></tr></thead>
              <tbody>{matches.map(({ asset, price, timestamp: time }) => {
                const age = dataUpdatedAt - Date.parse(time)
                return (
                  <tr key={asset} className={selected === asset ? 'chosen' : ''}>
                    <td><button aria-pressed={selected === asset} onClick={() => select(asset)}>{asset}</button></td>
                    <td>{new Big(price).toFixed()}</td>
                    <td><time dateTime={time}>{timestamp(new Date(time))}</time>
                      {!replay && (age > 60000 || age < 0) && <small>Check quote time</small>}
                    </td>
                  </tr>
                )
              })}</tbody>
            </table>
          ) : <p>{data.quotes.length ? 'No matching symbols.' : 'No prices published yet.'}</p>}
          <p>{replay ? 'Recorded prices follow the simulation clock.' : 'Prices may be delayed.'} Select a symbol to fill the order ticket.</p>
        </>}
      </div>
    </Panel>
  )
}
