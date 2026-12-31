import Big from 'big.js'
import { notify } from '../../shared/notifications'
import { client } from '../auth/session'
import { usd } from '../portfolios/portfolio'
import { pending, rejectionMessage, type Intent, type Order, type Fill } from './orderApi'

type Summary = Pick<Intent, 'asset' | 'side'> & { quantity: string | Order['quantity'] }
type EventOrder = Pick<Order, 'id' | 'portfolioId' | 'asset' | 'side' | 'quantity' | 'state'>
type Trade = Fill & Pick<Order, 'asset' | 'side' | 'portfolioId'> & { orderId: string }
export type OrderEvent = { eventId: string } & (
  | { order: EventOrder }
  | { trade: Trade }
  | { orderId: string; rejectionReason: string }
)

const completed = new Set<string>()

export function clearOrderNotifications() {
  completed.clear()
  notify.clear()
}

function summary(order: Summary) {
  const count = String(order.quantity)
  return [order.side === 'BUY' ? 'Buy' : 'Sell', count, count === '1' ? 'share of' : 'shares of', order.asset].join(' ')
}

export function submissionFailed(order: Intent, message?: string) {
  notify.error(message ? 'Order submission failed' : 'Order submission unconfirmed',
    summary(order) + '. ' + (message ?? 'Check order history or retry the same order.'))
}

function finish(id: string, title: string, description: string, rejected = false) {
  if (completed.has(id)) return
  completed.add(id)
  if (rejected) notify.error(title, description)
  else notify.success(title, description)
}

export function orderUpdated(order: Order) {
  if (order.state === 'EXECUTED') finish(order.id, 'Order executed', summary(order))
  if (order.state === 'REJECTED') {
    finish(order.id, 'Order rejected', summary(order) + '. ' + rejectionMessage(order.rejectionReason), true)
  }
}

export function submitted(order: Order) {
  if (completed.has(order.id)) return
  if (pending(order)) notify.success('Order submitted', summary(order))
  else orderUpdated(order)
}

export function orderEvent(event: OrderEvent) {
  if ('order' in event) return
  if ('trade' in event) {
    const { trade } = event
    const description = summary({ ...trade, quantity: trade.executionQuantity })
    const price = String(trade.executionPrice ?? '')
    const execution = /^[0-9]+([.][0-9]+)?$/.test(price) ? description + ' at ' + usd(new Big(price)) : description
    finish(trade.orderId, 'Order executed', execution)
  } else {
    const { orderId, rejectionReason } = event
    const order = client.getQueryData<Order>(['orders', 'detail', orderId])
    const reason = rejectionMessage(rejectionReason)
    finish(orderId, 'Order rejected', order ? summary(order) + '. ' + reason : reason, true)
  }
}
