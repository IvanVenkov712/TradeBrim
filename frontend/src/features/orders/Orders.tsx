import { useContext, useEffect, useMemo, useRef, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { useQuery } from '@tanstack/react-query'
import Big from 'big.js'
import { Realtime } from '../../realtime'
import { Market } from '../market/Market'
import { Page, Panel } from '../../shared/UI'
import { usd } from '../portfolios/portfolio'
import { Ticket } from './Ticket'
import { lookup, pending, refreshBalances, rejectionMessage, states, useBooks, type Order, type Results, type Fill } from './orderApi'
import './orders.css'

function date(value: string) {
  return new Date(value).toLocaleString('en-US', { timeZone: 'UTC', dateStyle: 'medium', timeStyle: 'medium' }) + ' UTC'
}

function status(order: Order) {
  return <span className={'state ' + order.state}>{states[order.state] ?? 'Status unavailable'}</span>
}

// Portfolio consumes approval and execution independently of Order.
function useBalanceUpdates(rows?: Order[]) {
  const previous = useRef(new Map<string, string>())
  useEffect(() => {
    if (!rows) return
    const changed = rows.some(row => previous.current.get(row.id) !== row.state)
    previous.current = new Map(rows.map(row => [row.id, row.state]))
    if (!changed || !rows.length) return
    refreshBalances()
    const timer = window.setTimeout(refreshBalances, 5000)
    return () => clearTimeout(timer)
  }, [rows])
}

function poll(count: number) {
  return count < 20 ? 3000 : 15000
}

export function Orders() {
  const [params, setParams] = useSearchParams()
  const page = Number(params.get('page') ?? 0)
  const state = params.get('state') ?? ''
  const connection = useContext(Realtime)
  const books = useBooks()
  const history = useQuery({
    queryKey: ['orders', 'history', page, state],
    queryFn: ({ signal }) => lookup<Results<Order>>(
      'orders?' + new URLSearchParams({ page: String(page), size: '20', ...(state && { state }) }), signal),
    refetchInterval: query => !connection && query.state.data?.content.some(pending) ? poll(query.state.dataUpdateCount) : false,
    retry: false,
  })
  const rows = history.data?.content
  useBalanceUpdates(rows)
  const filter = <select aria-label="Order status" value={state} onChange={event => setParams({ state: event.target.value })}>
    <option value="">All statuses</option>
    {Object.entries(states).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
  </select>

  return (
    <Page title="Orders">
      <Panel title="Order history" action={filter}>
        {history.isPending && <p>Loading orders…</p>}
        {history.isError && <p role="alert">History unavailable or outdated. <button onClick={() => history.refetch()}>Retry</button></p>}
        {books.isError && <p>Portfolio names unavailable. <button onClick={() => books.refetch()}>Retry</button></p>}
        {rows && <div className="scroll">
          <table className="history">
            <thead><tr>
              <th className="wide-column">Submitted</th><th>Asset</th><th>Side</th>
              <th className="numeric">Shares</th><th className="wide-column">Portfolio</th><th>Status</th>
            </tr></thead>
            <tbody>
              {rows.map(order => <tr key={order.id}>
                <td className="wide-column">{date(order.createdAt)}</td>
                <td><Link to={'/orders/' + order.id}>{order.asset}</Link></td>
                <td>{order.side === 'BUY' ? 'Buy' : 'Sell'}</td>
                <td className="numeric">{String(order.quantity)}</td>
                <td className="wide-column">{books.data?.find(book => book.id === order.portfolioId)?.name ?? 'Unavailable'}</td>
                <td>{status(order)}</td>
              </tr>)}
              {!rows.length && <tr><td colSpan={6}>No matching orders</td></tr>}
            </tbody>
          </table>
        </div>}
        <div className="row pagination">
          <button disabled={!page} onClick={() => setParams({ state, page: String(page - 1) })}>Previous</button>
          <button onClick={() => history.refetch()} disabled={history.isFetching}>Refresh</button>
          <button disabled={page + 1 >= Number(history.data?.totalPages ?? 0)}
            onClick={() => setParams({ state, page: String(page + 1) })}>Next</button>
        </div>
      </Panel>
    </Page>
  )
}

export function OrderDetail() {
  const id = encodeURIComponent(useParams().orderId!)
  const connection = useContext(Realtime)
  const books = useBooks()
  const detail = useQuery({
    queryKey: ['orders', 'detail', id],
    queryFn: ({ signal }) => lookup<Order>('orders/' + id, signal),
    refetchInterval: query => !connection && query.state.data && pending(query.state.data) ? poll(query.state.dataUpdateCount) : false,
    retry: false,
  })
  const order = detail.data
  useBalanceUpdates(useMemo(() => order ? [order] : undefined, [order]))
  const fills = useQuery({
    queryKey: ['trades', id],
    queryFn: ({ signal }) => lookup<Results<Fill>>('trades?orderId=' + id, signal),
    enabled: order?.state === 'EXECUTED',
    refetchInterval: query => !query.state.data?.content.length && query.state.dataUpdateCount < 10 ? 3000 : false,
    retry: false,
  })
  const fill = fills.data?.content?.[0]
  const book = books.data?.find(item => item.id === order?.portfolioId)
  return (
    <Page title="Order details" back="/orders">
      {detail.isPending && <p>Loading order…</p>}
      {detail.isError && <p role="alert">{order ? 'Refresh failed. Showing last known state.' : detail.error.message}
        <button onClick={() => detail.refetch()}>Retry</button></p>}
      {order && <Panel title={order.asset} action={<button onClick={() => detail.refetch()}>Refresh</button>}>
        <div className="order-info">
          <strong role="status">{status(order)}</strong>
          <p>{order.type === 'MARKET' ? 'Market' : 'Order'} · {order.side === 'BUY' ? 'Buy' : 'Sell'} · {String(order.quantity)} shares</p>
          {book ? <Link to={'/portfolios/' + book.id}>{book.name}</Link> : <p>Portfolio name unavailable</p>}
          <p>Submitted {date(order.createdAt)}</p>
          <p>Last updated {date(order.updatedAt)}</p>
          {pending(order) && <p>Submission recorded. Execution remains unconfirmed.</p>}
          {order.state === 'REJECTED' && <p>{rejectionMessage(order.rejectionReason)}</p>}
          {order.state === 'EXECUTED' && <>
            <h2>Execution</h2>
            {fill ? <p>{String(fill.executionQuantity)} shares at {usd(new Big(String(fill.executionPrice)))} USD per share</p>
              : <p>{fills.isError ? 'Execution lookup failed.' : 'Execution details pending.'}
                <button onClick={() => fills.refetch()}>Refresh trade</button></p>}
            <p>Portfolio settlement is unconfirmed. Cash and holdings may update later.</p>
          </>}
        </div>
      </Panel>}
    </Page>
  )
}

export function Trade() {
  const [asset, setAsset] = useState('')
  return (
    <Page title="Trade">
      <div className="trading">
        <Market selected={asset} select={setAsset} />
        <Ticket asset={asset} />
      </div>
    </Page>
  )
}
