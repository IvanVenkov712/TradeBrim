import { useContext, useEffect, useRef } from 'react'
import { Link, useLocation, useParams, useSearchParams } from 'react-router'
import { useInfiniteQuery, useQuery, type InfiniteData } from '@tanstack/react-query'
import Big from 'big.js'
import { Realtime } from '../../realtime'
import { Market } from '../market/Market'
import { Page, Panel } from '../../shared/UI'
import { usd } from '../portfolios/portfolio'

import { lookup, pending, rejectionMessage, states, useBooks, type Order, type Results, type Fill } from './orderApi'
import { poll, useBalanceUpdates, useOrderDetail } from './useOrderDetail'
import './orders.css'

function date(value: string) {
  return new Date(value).toLocaleString('en-US', { timeZone: 'UTC', dateStyle: 'medium', timeStyle: 'medium' }) + ' UTC'
}

function status(order: Order) {
  return <span className={'state ' + order.state}>{states[order.state] ?? 'Status unavailable'}</span>
}

function historyRows({ pages }: InfiniteData<Results<Order>>) {
  const orders = new Map<string, Order>()
  for (const page of pages) {
    for (const order of page.content) {
      if (!orders.has(order.id)) orders.set(order.id, order)
    }
  }
  return Array.from(orders.values())
}

export function Orders() {
  const [params, setParams] = useSearchParams()
  const footer = useRef<HTMLDivElement>(null)
  const state = params.get('state') ?? ''
  const { search } = useLocation()
  const connection = useContext(Realtime)
  const books = useBooks()
  const history = useInfiniteQuery({
    queryKey: ['orders', 'history', state],
    initialPageParam: 0,
    queryFn: ({ signal, pageParam }) => lookup<Results<Order>>(
      'orders?' + new URLSearchParams({ page: String(pageParam), size: '20', ...(state && { state }) }), signal),
    getNextPageParam: (last, _, page) =>
      last.content.length && page + 1 < Number(last.totalPages) ? page + 1 : undefined,
    select: historyRows,
    gcTime: 0,
    refetchInterval: query => !connection && !query.state.error && query.state.data?.pages.some(page => page.content.some(pending))
      ? poll(query.state.dataUpdateCount) : false,
    retry: false,
  })
  const { data: rows, fetchNextPage, hasNextPage, isFetching, isError } = history
  useEffect(() => {
    if (!footer.current || !hasNextPage || isFetching || isError) return
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting) void fetchNextPage({ cancelRefetch: false })
    }, { rootMargin: '0px 0px 300px' })
    observer.observe(footer.current)
    return () => observer.disconnect()
  }, [state, hasNextPage, isFetching, isError, fetchNextPage])
  useBalanceUpdates(rows)
  const filter = <select aria-label="Order status" value={state} onChange={event => {
    const value = event.target.value
    setParams(value ? { state: value } : {})
  }}>
    <option value="">All statuses</option>
    {Object.entries(states).map(([key, label]) => <option key={key} value={key}>{label}</option>)}
  </select>

  return (
    <Page title="Orders">
      <Panel title="Order history" action={filter}>
        {history.isPending && <p className="history-note" role="status">Loading orders…</p>}
        {isError && !history.isFetchNextPageError && <p className="history-note" role="alert">{rows ? 'Refresh failed. Showing previous orders.' : 'History unavailable.'}</p>}
        {books.isError && <p className="history-note" role="alert">Portfolio names may be unavailable. <button disabled={books.isFetching} onClick={() => books.refetch()}>Retry</button></p>}
        {rows && <div className="scroll">
          <table className="history">
            <thead><tr>
              <th className="wide-column">Submitted</th><th>Asset</th><th>Side</th>
              <th className="numeric">Shares</th><th className="wide-column">Portfolio</th><th>Status</th>
            </tr></thead>
            <tbody>
              {rows.map(order => <tr key={order.id}>
                <td className="wide-column">{date(order.createdAt)}</td>
                <td><Link state={{ historySearch: search }} to={'/orders/' + order.id}>{order.asset}</Link></td>
                <td>{order.side === 'BUY' ? 'Buy' : 'Sell'}</td>
                <td className="numeric">{String(order.quantity)}</td>
                <td className="wide-column">{books.isPending ? 'Loading…' : books.data?.find(book => book.id === order.portfolioId)?.name ?? 'Unavailable'}</td>
                <td>{status(order)}</td>
              </tr>)}
              {!rows.length && <tr><td colSpan={6}>{state ? 'No matching orders' : 'No orders yet'}</td></tr>}
            </tbody>
          </table>
        </div>}
        <div className="row history-note" ref={footer}>
          {history.isFetchingNextPage && <span role="status">Loading more orders…</span>}
          {history.isFetchNextPageError && <span role="alert">Couldn’t load more orders.</span>}
          <button disabled={isFetching} onClick={() => history.isFetchNextPageError
            ? fetchNextPage({ cancelRefetch: false })
            : history.refetch({ cancelRefetch: false })}>{isError ? 'Retry' : 'Refresh'}</button>
        </div>
      </Panel>
    </Page>
  )
}

export function OrderDetail() {
  const search = useLocation().state?.historySearch
  const id = encodeURIComponent(useParams().orderId!)
  const books = useBooks()
  const detail = useOrderDetail(id)
  const order = detail.data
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
    <Page title="Order details" back={typeof search === 'string' && search.startsWith('?') ? '/orders' + search : '/orders'}>
      {detail.isPending && <p>Loading order…</p>}
      {detail.isError && <p role="alert">{order ? 'Refresh failed. Showing last known state.' : 'Order unavailable.'}
        {!order && <button disabled={detail.isFetching} onClick={() => detail.refetch()}>Retry</button>}</p>}
      {order && <Panel title={order.asset} action={<button disabled={detail.isFetching} onClick={() => detail.refetch()}>Refresh</button>}>
        <div className="order-info">
          <strong role="status">{status(order)}</strong>
          <p>{order.type === 'MARKET' ? 'Market' : 'Order'} · {order.side === 'BUY' ? 'Buy' : 'Sell'} · {String(order.quantity)} shares</p>
          {book ? <Link to={'/portfolios/' + book.id}>{book.name}</Link> : <p>{books.isPending ? 'Loading portfolio…' : 'Portfolio name unavailable'}</p>}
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
  return (
    <Page title="Trade">
      <Market />
    </Page>
  )
}
