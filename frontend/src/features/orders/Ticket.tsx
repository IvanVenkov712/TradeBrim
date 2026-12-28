import { useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { useSession } from '../auth/session'
import { Field, Panel } from '../../shared/UI'
import { place, useBooks, type Intent } from './orderApi'

function restore(storage: string): Intent | null {
  try {
    return JSON.parse(sessionStorage.getItem(storage) ?? 'null')
  } catch {
    return null
  }
}

export function Ticket({ asset }: { asset: string }) {
  const storage = 'tradebrim.pending.' + useSession().username
  const [intent, setIntent] = useState(() => restore(storage))
  const [uncertain, setUncertain] = useState(!!intent)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const lock = useRef(false)
  const books = useBooks()
  const navigate = useNavigate()
  const name = books.data?.find(book => book.id === intent?.portfolioId)?.name

  function review(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    const quantity = String(fields.get('quantity')).trim()
    if (!/^[1-9][0-9]*$/.test(quantity)) return setError('Enter a positive whole number of shares.')
    if (!asset.trim() || asset.length > 255) return setError('Select a valid market symbol.')
    setError('')
    setIntent({
      portfolioId: String(fields.get('portfolio')), asset, quantity,
      side: fields.get('side') === 'BUY' ? 'BUY' : 'SELL', key: crypto.randomUUID(),
    })
  }

  function edit() {
    sessionStorage.removeItem(storage)
    setUncertain(false)
    setIntent(null)
    setError('')
  }

  async function submit() {
    if (!intent || lock.current) return
    try {
      sessionStorage.setItem(storage, JSON.stringify(intent))
    } catch {
      return setError('Enable session storage to safely retry orders.')
    }
    lock.current = true
    setBusy(true)
    setError('')
    try {
      const result = await place(intent)
      if (typeof result === 'string') {
        setError(result)
      } else {
        sessionStorage.removeItem(storage)
        navigate('/orders/' + result.id)
      }
    } catch {
      setUncertain(true)
    } finally {
      lock.current = false
      setBusy(false)
    }
  }

  return (
    <Panel title={intent ? 'Review market order' : 'Market order'}>
      <form className="ticket" hidden={!!intent} onSubmit={review}>
        <Field label="Portfolio">
          <select name="portfolio" required>
            <option value="">Choose portfolio</option>
            {books.data?.map(book => <option key={book.id} value={book.id}>{book.name}</option>)}
          </select>
        </Field>
        {books.isError && <p role="alert">Portfolio list unavailable. <button type="button" onClick={() => books.refetch()}>Retry</button></p>}
        {books.data?.length === 0 && <Link to="/portfolios">Create a portfolio</Link>}
        <Field label="Asset"><input value={asset} readOnly placeholder="Select an asset" /></Field>
        <Field label="Side"><select name="side"><option value="BUY">Buy</option><option value="SELL">Sell</option></select></Field>
        <Field label="Shares"><input name="quantity" required inputMode="numeric" /></Field>
        <button disabled={!asset || !books.data?.length} className="primary">Review order</button>
      </form>
      {intent && <div className="ticket">
        <strong>{intent.side === 'BUY' ? 'Buy' : 'Sell'} · {intent.quantity} shares · {intent.asset}</strong>
        <p>{name ?? 'Portfolio name unavailable'}</p>
        <p>Market price is determined at execution and may differ from the displayed price.</p>
        {uncertain && <p role="alert">Submission unconfirmed. Check <Link to="/orders">history</Link> or retry this exact order. Starting over could duplicate it.</p>}
        <button className="primary" disabled={busy || (!name && !uncertain)} onClick={submit}>
          {busy ? 'Submitting…' : uncertain ? 'Retry same order' : 'Submit market order'}
        </button>
        <button disabled={busy} onClick={() => {
          if (!uncertain || window.confirm('The order may already exist. Discard its retry information?')) edit()
        }}>{uncertain ? 'Discard retry' : 'Edit order'}</button>
      </div>}
      {error && <p role="alert" className="order-error">{error}</p>}
    </Panel>
  )
}
