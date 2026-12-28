import { useRef } from 'react'
import { ArrowRight, Plus, X } from 'lucide-react'
import { Link } from 'react-router'
import { Page, Field, Empty } from '../../shared/UI'
import { OrderTable } from '../orders/Orders'
import layers from './layers.svg'

export function Portfolios() {
  const dialog = useRef<HTMLDialogElement>(null)
  return (
    <Page title="Portfolios">
      <section className="panel welcome">
        <img src={layers} width="420" height="164" alt="" />
        <h2>Create your first portfolio</h2>
        <p>Set a virtual USD balance to start trading simulated stocks.</p>
        <button className="primary" onClick={() => dialog.current?.showModal()}>
          <Plus size={18} /> Create portfolio
        </button>
      </section>
      <OrderTable recent />
      <dialog ref={dialog} aria-labelledby="create-title">
        <div className="row">
          <h2 id="create-title">Create portfolio</h2>
          <button aria-label="Close" onClick={() => dialog.current?.close()}><X size={20} /></button>
        </div>
        <Field label="Portfolio name"><input maxLength={50} /></Field>
        <Field label="Starting cash (USD)"><input inputMode="decimal" /></Field>
        <p>Portfolio creation is unavailable in this preview.</p>
        <button className="primary" disabled>Create portfolio</button>
      </dialog>
    </Page>
  )
}

export function PortfolioDetail() {
  return (
    <Page title="Portfolio details" back="/portfolios">
      <div className="panel">
        <Empty title="Portfolio unavailable">Connect your account to view cash and positions.</Empty>
      </div>
      <Link className="back" to="/trade">Go to trade <ArrowRight size={16} /></Link>
    </Page>
  )
}
