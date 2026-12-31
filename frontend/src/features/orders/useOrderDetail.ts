import { useContext, useEffect, useMemo, useRef } from 'react'
import { useQuery } from '@tanstack/react-query'
import { orderUpdated } from './orderNotifications'
import { Realtime } from '../../realtime'
import { lookup, pending, refreshBalances, type Order } from './orderApi'

// Portfolio consumes approval and execution independently of Order.
export function useBalanceUpdates(rows?: Order[]) {
  const previous = useRef(new Map<string, string>())
  useEffect(() => {
    if (!rows) return
    for (const row of rows) {
      const before = previous.current.get(row.id)
      if (before && before !== row.state) orderUpdated(row)
    }
    const changed = rows.some(row => previous.current.get(row.id) !== row.state)
    previous.current = new Map(rows.map(row => [row.id, row.state]))
    if (!changed || !rows.length) return
    refreshBalances()
    const timer = window.setTimeout(refreshBalances, 5000)
    return () => clearTimeout(timer)
  }, [rows])
}

export function poll(count: number) {
  return count < 20 ? 3000 : 15000
}

export function useOrderDetail(id: string) {
  const connection = useContext(Realtime)
  const detail = useQuery({
    enabled: !!id,
    queryKey: ['orders', 'detail', id],
    queryFn: ({ signal }) => lookup<Order>('orders/' + id, signal),
    refetchInterval: query => !connection && query.state.data && pending(query.state.data) ? poll(query.state.dataUpdateCount) : false,
    retry: false,
  })
  const order = detail.data
  useBalanceUpdates(useMemo(() => order ? [order] : undefined, [order]))
  return detail
}
