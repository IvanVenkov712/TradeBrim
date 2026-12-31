import { useState } from 'react'
import Big from 'big.js'
import { timestamp, type Quote } from './quote'

export function PriceChart({ points }: { points: Quote[] }) {
  const [cursor, setCursor] = useState<number>()
  const latest = points[points.length - 1]
  const start = Date.parse(points[0].timestamp)
  const span = Date.parse(latest.timestamp) - start
  const values = points.map(q => Number(q.price))
  const low = Math.min(...values)
  const high = Math.max(...values)
  const decimals = Math.max(2, ...points.map(q => q.price.split('.')[1]?.length ?? 0))
  const positions = points.map((q, i) => ({
    x: span ? 100 * (Date.parse(q.timestamp) - start) / span : 50,
    y: high === low ? 50 : 100 * (high - values[i]) / (high - low),
  }))
  const index = cursor === undefined ? points.length - 1 : Math.min(cursor, points.length - 1)
  const current = points[index]
  const marker = positions[index]
  const change = new Big(latest.price).minus(points[0].price)
  const ticks = high === low ? [50] : [0, 25, 50, 75, 100]

  return (
    <>
      <div className="quote-head">
        <div className="row"><h2>{latest.asset}</h2><span>USD</span></div>
        <div className="last-price">
          <strong>${new Big(latest.price).toFixed(decimals)}</strong>
          {span > 0 && <span className={change.gt(0) ? 'gain' : change.lt(0) ? 'loss' : ''}>
            {change.gt(0) && '+'}{change.toFixed()} over chart
          </span>}
        </div>
        <time dateTime={latest.timestamp}>{timestamp(new Date(latest.timestamp))} UTC</time>
      </div>
      <div className="plot" onPointerLeave={() => setCursor(undefined)}
        onPointerMove={event => {
          const bounds = event.currentTarget.getBoundingClientRect()
          const x = 100 * (event.clientX - bounds.left) / bounds.width
          setCursor(positions.reduce((best, point, i) =>
            Math.abs(point.x - x) < Math.abs(positions[best].x - x) ? i : best, 0))
        }}>
        {ticks.map(tick => <div key={tick} className="gridline" style={{ top: tick + '%' }}>
          <span>{(high - (high - low) * tick / 100).toFixed(decimals + (high - low < 0.04 && high !== low ? 2 : 0))}</span>
        </div>)}
        <svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-hidden="true">
          <polyline points={positions.map(p => p.x + ',' + p.y).join(' ')}
            fill="none" stroke="currentColor" strokeWidth="2" vectorEffect="non-scaling-stroke" />
        </svg>
        <div className="marker" style={{ left: marker.x + '%', top: marker.y + '%' }} />
        {!span && <p>Waiting for the next quote</p>}
        {cursor !== undefined && <output style={{ left: marker.x + '%', transform: 'translateX(-' + marker.x + '%)' }}>
          ${current.price} · {timestamp(new Date(current.timestamp))} UTC
        </output>}
      </div>
      <div className="chart-times">
        {span > 0 && <span>{timestamp(new Date(start))}</span>}
        <span>{timestamp(new Date(latest.timestamp))} UTC</span>
      </div>
      {span > 0 && <input type="range" min={0} max={points.length - 1} value={index}
        aria-label="Inspect session quotes" aria-valuetext={current.price + ' USD at ' + timestamp(new Date(current.timestamp)) + ' UTC'}
        onChange={event => setCursor(event.target.valueAsNumber)} onBlur={() => setCursor(undefined)} />}
    </>
  )
}
