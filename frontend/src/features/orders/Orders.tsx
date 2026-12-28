import { ArrowRight, ClipboardList } from 'lucide-react'
import { Market } from '../market/Market'
import { useState } from 'react'
import { Link } from 'react-router'
import { Empty, Field, Page, Panel } from '../../shared/UI'

export function OrderTable({ recent = false }: { recent?: boolean }) {
  const action = recent && <Link to="/orders">View all orders <ArrowRight size={15} /></Link>
  return (
    <Panel title={recent ? 'Recent orders' : 'Order history'} action={action}>
      <div className="scroll">
        <table aria-label="Orders">
          <thead>
            <tr>
              <th className="wide-column">Submitted</th><th>Asset</th><th>Side</th>
              <th className="numeric">Shares</th><th className="wide-column">Portfolio</th><th>Status</th>
            </tr>
          </thead>
          <tbody>
            <tr><td colSpan={6}><ClipboardList size={19} /> No orders to display</td></tr>
          </tbody>
        </table>
      </div>
    </Panel>
  )
}

export function Orders() {
  return <Page title="Orders"><OrderTable /></Page>
}

export function OrderDetail() {
  return (
    <Page title="Order details" back="/orders">
      <div className="panel">
        <Empty title="Order unavailable">Order status and execution details require a connected account.</Empty>
      </div>
    </Page>
  )
}

export function Trade() {
  const [asset, setAsset] = useState('')
  return (
    <Page title="Trade">
      <div className="trading">
        <Market selected={asset} select={setAsset} />
        <Panel title="Market order">
          <div className="ticket">
            <Field label="Portfolio"><select disabled><option>Unavailable</option></select></Field>
            <Field label="Asset"><input value={asset} readOnly placeholder="Select an asset" /></Field>
            <Field label="Side"><select><option>Buy</option><option>Sell</option></select></Field>
            <Field label="Shares"><input inputMode="numeric" /></Field>
            <button disabled className="primary">Review order</button>
            <p>Trading is disabled in this preview.</p>
          </div>
        </Panel>
      </div>
    </Page>
  )
}
