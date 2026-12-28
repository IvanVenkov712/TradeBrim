import Big from 'big.js'
import { parse, LosslessNumber, stringify } from 'lossless-json'
import { api } from '../auth/session'

export type Portfolio = { id: string; name: string; cash: LosslessNumber; reservedCash: LosslessNumber }
export type Position = { asset: string; quantity: LosslessNumber }

export async function read<T>(path: string, signal: AbortSignal): Promise<T> {
  const response = await api('portfolios/' + path, { signal })
  if (response.status === 404) throw new Error('Portfolio unavailable. Check your portfolio list.')
  if (response.status === 403) throw new Error('Your account lacks portfolio access.')
  if (!response.ok) throw new Error('Unable to load portfolio data.')
  return parse(await response.text()) as T
}

export async function create(name: string, cash: string) {
  const response = await api('portfolios/create', {
    method: 'POST', headers: { 'Content-Type': 'application/json' },
    body: stringify({ name, initialCash: new LosslessNumber(cash) }),
  })
  if (response.status === 409) return 'You already have a portfolio with this name.'
  if (response.status === 400) return 'Check the name and starting cash.'
  if (response.status === 403) return 'Your account cannot create portfolios.'
  if (!response.ok) throw new Error()
  return parse(await response.text()) as Portfolio
}

export function balances(portfolio: Portfolio) {
  const total = new Big(portfolio.cash.toString())
  const reserved = new Big(portfolio.reservedCash.toString())
  return [
    ['Available cash', total.minus(reserved)],
    ['Reserved cash', reserved],
    ['Total cash', total],
  ] as const
}

export function usd(amount: Big) {
  const [whole, fraction = ''] = amount.toFixed().split('.')
  const dollars = BigInt(whole.replace('-', '')).toLocaleString('en-US')
  return (amount.lt(0) ? '−$' : '$') + dollars + '.' + fraction.padEnd(2, '0')
}
