import Big from 'big.js'
import { ArrowDownRight, ArrowUpRight } from 'lucide-react'
import { useRef, useState } from 'react'
import { Link } from 'react-router'
import { sessionToken, useSession } from '../auth/session'
import { Field, Panel } from '../../shared/UI'
import { usd } from '../portfolios/portfolio'
import { place, rejectionMessage, states, useBooks, type Intent } from './orderApi'
import { submitted, submissionFailed } from './orderNotifications'
import { useOrderDetail } from './useOrderDetail'

function restore(storage: string): Intent | null {
  try {
    return JSON.parse(sessionStorage.getItem(storage) ?? 'null')
  } catch {
    return null
  }
}

function savedPreference(key: string) {
  try {
    return localStorage.getItem(key) ?? ''
  } catch {
    return ''
  }
}

function Receipt({ id }: { id: string }) {
  const detail = useOrderDetail(id)
  const order = detail.data
  return (
    <div className="receipt" role="status">
      {order && <>
        <Link to={'/orders/' + id}>{order.side === 'BUY' ? 'Buy' : 'Sell'} &middot; {String(order.quantity)} {String(order.quantity) === '1' ? 'share' : 'shares'} &middot; {order.asset}</Link>
        <strong className={'state ' + order.state}>{states[order.state] ?? 'Status unavailable'}</strong>
        {order.state === 'REJECTED' && <p>{rejectionMessage(order.rejectionReason)}</p>}
      </>}
      {detail.isError && <p>Order status refresh failed. <button onClick={() => detail.refetch()}>Retry</button></p>}
    </div>
  )
}

export function Ticket({ asset, price }: { asset: string; price?: string }) {
  const { username } = useSession()
  const storage = 'tradebrim.pending.' + username
  const preference = 'tradebrim.portfolio.' + username
  const [intent, setIntent] = useState(() => restore(storage))
  const quantityKey = 'tradebrim.shares.' + username
  const [selected, setSelected] = useState(() => intent?.portfolioId ?? savedPreference(preference))
  const [shares, setShares] = useState(() => intent?.quantity ?? savedPreference(quantityKey))
  const [busy, setBusy] = useState(false)
  const [receipt, setReceipt] = useState('')
  const lock = useRef(false)
  const books = useBooks()
  const portfolio = books.data?.find(book => book.id === selected) ??
    (books.data?.length === 1 ? books.data[0] : undefined)
  const valid = /^[1-9][0-9]*$/.test(shares)
  const estimate = price && valid ? usd(new Big(price).times(shares).round(2)) : null
  const disabled = busy || !portfolio || !asset.trim() || asset.length > 255 || !valid

  function chooseShares(value: string) {
    setShares(value)
    try {
      if (value === '') localStorage.removeItem(quantityKey)
      else if (/^[1-9][0-9]*$/.test(value)) localStorage.setItem(quantityKey, value)
    } catch {
      // Keep the selection in memory when storage is disabled.
    }
  }

  function choose(id: string) {
    setSelected(id)
    try {
      localStorage.setItem(preference, id)
    } catch {
      // The in-memory selection still works when storage is disabled.
    }
  }

  async function submit(order: Intent) {
    if (lock.current) return
    const token = sessionToken()
    try {
      sessionStorage.setItem(storage, JSON.stringify(order))
    } catch {
      return submissionFailed(order, 'Enable session storage to safely retry orders.')
    }
    lock.current = true
    setBusy(true)
    setIntent(order)
    setReceipt('')
    try {
      const result = await place(order)
      if (token !== sessionToken()) return
      sessionStorage.removeItem(storage)
      setIntent(null)
      if (typeof result === 'string') {
        submissionFailed(order, result)
      } else {
        submitted(result)
        setReceipt(result.id)
      }
    } catch {
      if (token === sessionToken()) submissionFailed(order)
      // Keep the original payload and key until the outcome is known.
      setIntent(order)
    } finally {
      lock.current = false
      setBusy(false)
    }
  }

  function send(side: Intent['side']) {
    if (disabled || intent || !portfolio) return
    void submit({ portfolioId: portfolio.id, asset, quantity: shares, side, key: crypto.randomUUID() })
  }

  return (
    <Panel title="Market order">
      <div className="ticket">
        <div className="row">Asset <strong>{asset || '—'}</strong></div>
        <Field label="Portfolio">
          <select name="portfolio" disabled={!!intent || !books.data?.length}
            value={portfolio?.id ?? ''} onChange={event => choose(event.target.value)}>
            <option value="" disabled>{books.isPending ? 'Loading portfolios…' : 'Choose portfolio'}</option>
            {books.data?.map(book => <option key={book.id} value={book.id}>{book.name}</option>)}
          </select>
        </Field>
        {books.isError && <p role="alert">Portfolio list unavailable. <button onClick={() => books.refetch()}>Retry</button></p>}
        {books.data?.length === 0 && <Link to="/portfolios">Create a portfolio</Link>}
        <Field label="Shares"><input name="quantity" inputMode="numeric" placeholder="Whole shares"
          disabled={!!intent} value={shares} onFocus={event => event.target.select()}
          onChange={event => chooseShares(event.target.value)} /></Field>
        <div className="quantities" role="group" aria-label="Set shares">
          {[1, 5, 10, 25].map(count => <button key={count} disabled={!!intent}
            onClick={() => chooseShares(String(count))}>{count}</button>)}
        </div>
        {shares && !valid && <p role="alert">Enter a positive whole number of shares.</p>}
        <div className="row">Last price <strong>{price ? '$' + new Big(price).toFixed(2) : '—'}</strong></div>
        <div className="row">Est. value <strong>{estimate ?? '—'}</strong></div>
        {intent ? <>
          <strong>{intent.side === 'BUY' ? 'Buy' : 'Sell'} &middot; {intent.quantity} shares &middot; {intent.asset}</strong>
          <p>{books.data?.find(book => book.id === intent.portfolioId)?.name ?? 'Portfolio name unavailable'}</p>
          {busy ? <p role="status">Submitting order…</p> : <>
            <p role="alert">Submission unconfirmed. Check <Link to="/orders">history</Link> or retry this exact order.</p>
            <button className="primary" onClick={() => submit(intent)}>Retry same order</button>
            <button onClick={() => {
              if (!window.confirm('The order may already exist. Discard its retry information?')) return
              sessionStorage.removeItem(storage)
              setIntent(null)
            }}>Discard retry</button>
          </>}
        </> : <>
          <div className="sides">
            <button disabled={disabled} onClick={() => send('BUY')}><ArrowUpRight size={16}/> Buy</button>
            <button disabled={disabled} onClick={() => send('SELL')}><ArrowDownRight size={16}/> Sell</button>
          </div>
          <p>Orders submit immediately at market. Execution price may vary.</p>
        </>}
        {receipt && <Receipt id={receipt} />}
      </div>
    </Panel>
  )
}
