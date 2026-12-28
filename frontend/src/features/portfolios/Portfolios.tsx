import { useRef, useState, type FormEvent } from 'react'
import { Plus, X, RefreshCw, ChevronRight } from 'lucide-react'
import { Link, useNavigate, useParams } from 'react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Page, Field, Empty, Panel } from '../../shared/UI'
import { balances, create, read, usd, type Portfolio, type Position } from './portfolio'
import layers from './layers.svg'
import './portfolio.css'

function usePortfolioRead<T>(path: string) {
  return useQuery({
    queryKey: ['portfolios', path],
    queryFn: ({ signal }) => read<T>(path, signal),
    retry: false,
  })
}

function Refresh({ refresh, loading }: { refresh: () => void; loading: boolean }) {
  return <button className="refresh" disabled={loading} onClick={refresh}>
    <RefreshCw size={15} />{loading ? 'Updating…' : 'Refresh'}
  </button>
}

function Cash({ portfolio }: { portfolio: Portfolio }) {
  return <dl className="cash">
    {balances(portfolio).map(([label, amount]) => (
      <div key={label}><dt>{label}</dt><dd className={amount.lt(0) ? 'shortfall' : ''}>{usd(amount)}</dd></div>
    ))}
  </dl>
}

export function Portfolios() {
  const dialog = useRef<HTMLDialogElement>(null)
  const list = usePortfolioRead<Portfolio[]>('all')
  const client = useQueryClient()
  const navigate = useNavigate()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [uncertain, setUncertain] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return
    const data = new FormData(event.currentTarget)
    const name = String(data.get('name')).trim()
    const cash = String(data.get('cash')).trim()
    if (name.length < 3) return setError('Use at least three characters after trimming spaces.')
    if (!/^\d+(\.\d+)?$/.test(cash) || !/[1-9]/.test(cash))
      return setError('Enter a positive USD amount using digits and an optional decimal point.')
    setBusy(true)
    setError('')
    try {
      const result = await create(name, cash.replace(/^0+(?=\d)/, ''))
      if (!dialog.current) return
      if (typeof result === 'string') return setError(result)
      client.setQueryData(['portfolios', result.id], result)
      void client.invalidateQueries({ queryKey: ['portfolios', 'all'] })
      navigate('/portfolios/' + result.id)
    } catch {
      setUncertain(true)
      setError('Creation could not be confirmed. Close and check the refreshed list before trying again.')
      void list.refetch()
    } finally {
      setBusy(false)
    }
  }

  const add = <button className="primary" onClick={() => dialog.current?.showModal()}>
    <Plus size={18} /> Create portfolio
  </button>
  return (
    <Page title="Portfolios">
      <div className="row tools">
        <Refresh loading={list.isFetching} refresh={() => list.refetch()} />
        {!!list.data?.length && add}
      </div>
      {list.isPending && <p role="status">Loading portfolios…</p>}
      {list.isError && <p role="alert">{list.data ? 'Refresh failed. Showing previous balances.' : list.error.message}</p>}
      {list.data?.length === 0 && !list.isError && (
        <section className="panel welcome">
          <img src={layers} width="420" height="164" alt="" />
          <h2>Create your first portfolio</h2>
          <p>Set a virtual USD balance to start trading simulated stocks.</p>
          {add}
        </section>
      )}
      <div className="books">
        {list.data?.map(item => (
          <Link className="panel book" key={item.id} to={'/portfolios/' + item.id}>
            <div className="row"><h2>{item.name}</h2><ChevronRight size={18} /></div>
            <Cash portfolio={item} />
          </Link>
        ))}
      </div>
      <dialog ref={dialog} aria-labelledby="create-title" onCancel={event => {
        if (busy) event.preventDefault()
      }} onClose={() => { setError(''); setUncertain(false) }}>
        <div className="row">
          <h2 id="create-title">Create portfolio</h2>
          <button disabled={busy} aria-label="Close" onClick={() => dialog.current?.close()}><X size={20} /></button>
        </div>
        <form className="creation" onSubmit={submit}>
          <Field label="Portfolio name"><input name="name" required maxLength={50} pattern="[A-Za-z0-9 _\\-]{3,50}" /></Field>
          <p>Use 3–50 letters, digits, spaces, underscores or hyphens.</p>
          <Field label="Starting cash (USD)"><input name="cash" required inputMode="decimal" /></Field>
          {error && <p role="alert">{error}</p>}
          <button className="primary" disabled={busy || uncertain}>{busy ? 'Creating…' : 'Create portfolio'}</button>
        </form>
      </dialog>
    </Page>
  )
}

export function PortfolioDetail() {
  const path = encodeURIComponent(useParams().portfolioId!)
  const portfolio = usePortfolioRead<Portfolio>(path)
  const positions = usePortfolioRead<Position[]>(path + '/positions')
  function refresh() {
    void portfolio.refetch()
    void positions.refetch()
  }
  return (
    <Page title={portfolio.data?.name ?? 'Portfolio details'} back="/portfolios">
      <div className="row tools">
        <Refresh loading={portfolio.isFetching || positions.isFetching} refresh={refresh} />
      </div>
      {portfolio.isPending && <p role="status">Loading portfolio…</p>}
      {portfolio.isError && <p role="alert">{portfolio.data ? 'Cash refresh failed. Showing previous balances.' : portfolio.error.message}</p>}
      {portfolio.data && <>
        <section className="panel summary">
          <Cash portfolio={portfolio.data} />
          <p>USD · Reserved cash is held for pending purchases and included in total cash.</p>
        </section>
        <Panel title="Positions">
          {positions.isPending && <p role="status">Loading positions…</p>}
          {positions.isError && <p role="alert">{positions.data ? 'Refresh failed. Showing previous positions.' : positions.error.message}</p>}
          {positions.data?.length === 0 && <Empty title="No positions">Holdings appear here after settlement.</Empty>}
          {!!positions.data?.length && <>
            <table className="holdings">
              <thead><tr><th>Asset</th><th className="numeric">Total shares</th></tr></thead>
              <tbody>{positions.data.map(position => (
                <tr key={position.asset}><td>{position.asset}</td>
                  <td>{BigInt(position.quantity.toString()).toLocaleString('en-US')}</td></tr>
              ))}</tbody>
            </table>
            <p>Total shares include any shares reserved for sale. The service does not report reserved or available shares.</p>
          </>}
        </Panel>
      </>}
    </Page>
  )
}
