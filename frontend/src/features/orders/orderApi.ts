import { useQuery } from '@tanstack/react-query'
import { parse, stringify, LosslessNumber } from 'lossless-json'
import { api, client } from '../auth/session'
import { read, type Portfolio } from '../portfolios/portfolio'

export const states = {
  PENDING_APPROVAL: 'Awaiting approval',
  PENDING_EXECUTION: 'Approved · awaiting execution',
  EXECUTED: 'Executed',
  REJECTED: 'Rejected',
  CANCELED: 'Canceled',
}
const rejectionMessages = new Map([
  ['INSUFFICIENT_CASH', 'Your portfolio has too little available cash for this purchase.'],
  ['INSUFFICIENT_POSITION', 'You have fewer shares available to sell than you requested.'],
  ['UNKNOWN_MARKET_PRICE', 'The market price was unavailable when the order was reviewed.'],
  ['PORTFOLIO_NOT_FOUND', 'The selected portfolio could not be found.'],
  ['UNSUPPORTED_ORDER_TYPE', 'This order type is unsupported.'],
])

export function rejectionMessage(reason?: string | null) {
  return rejectionMessages.get(reason ?? '') ?? 'The reason for rejection is unavailable.'
}

export type Order = {
  id: string
  portfolioId: string
  asset: string
  side: 'BUY' | 'SELL'
  quantity: LosslessNumber
  type: string
  state: keyof typeof states
  rejectionReason?: string | null
  createdAt: string
  updatedAt: string
}
export type Fill = { executionQuantity: LosslessNumber; executionPrice: LosslessNumber }
export type Results<T> = { content: T[]; totalPages: LosslessNumber }
export type Intent = Pick<Order, 'portfolioId' | 'side' | 'asset'> & { quantity: string; key: string }

export function pending(order: Order) {
  return order.state === 'PENDING_APPROVAL' || order.state === 'PENDING_EXECUTION'
}

export function useBooks() {
  return useQuery({
    queryKey: ['portfolios', 'all'],
    queryFn: ({ signal }) => read<Portfolio[]>('all', signal),
    retry: false,
  })
}

export async function lookup<T>(path: string, signal: AbortSignal): Promise<T> {
  const response = await api(path, { signal: AbortSignal.any([signal, AbortSignal.timeout(12000)]) })
  if ([400, 404].includes(response.status)) throw new Error('Record unavailable.')
  if (!response.ok) throw new Error('Could not refresh data.')
  const data = parse(await response.text())
  if (path.includes('?') && !Array.isArray((data as Results<unknown>)?.content))
    throw new Error('Invalid page response.')
  return data as T
}

export function refreshBalances() {
  void client.invalidateQueries({ queryKey: ['portfolios'] })
}

export async function place({ key, quantity, ...fields }: Intent) {
  const response = await api('orders/create', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'Idempotency-Key': key },
    body: stringify({ ...fields, quantity: new LosslessNumber(quantity), type: 'MARKET' }),
    signal: AbortSignal.timeout(15000),
  })
  if (response.status === 400) return 'Check the portfolio, symbol and whole-share quantity.'
  if (response.status === 403) return 'Your account cannot place orders.'
  if (response.status === 409) return 'Submission conflict. Check order history before starting another order.'
  if (!response.ok) throw new Error()
  const order = parse(await response.text()) as Order
  if (!order?.id) throw new Error()
  client.setQueryData(['orders', 'detail', order.id], order)
  void client.invalidateQueries({ queryKey: ['orders', 'history'] })
  refreshBalances()
  return order
}
