import { useEffect, useRef, useState } from 'react'
import { createChart, CrosshairMode, LineSeries, type IChartApi, type ISeriesApi, type UTCTimestamp } from 'lightweight-charts'
import { RotateCcw } from 'lucide-react'
import Big from 'big.js'
import { timestamp, type Instrument } from './quote'

export default function PriceChart({ quote }: { quote: Instrument }) {
  const host = useRef<HTMLDivElement>(null)
  const chart = useRef<IChartApi | null>(null)
  const line = useRef<ISeriesApi<'Line'> | null>(null)
  const [cursor, setCursor] = useState<number>()
  const first = quote.history?.[0]
  const change = new Big(quote.price).minus(first?.price ?? quote.price)
  const inspected = cursor === undefined ? undefined : quote.history?.find(q => Date.parse(q.timestamp) === cursor)
  const current = inspected ?? quote

  useEffect(() => {
    const element = host.current!
    const api = createChart(element, {
      autoSize: true,
      layout: { attributionLogo: true, fontFamily: 'Inter, sans-serif' },
      crosshair: { mode: CrosshairMode.Normal },
      timeScale: { timeVisible: true, secondsVisible: true, rightOffset: 3 },
      handleScroll: { vertTouchDrag: false },
    })
    const series = api.addSeries(LineSeries, { lineWidth: 2, pointMarkersVisible: true, pointMarkersRadius: 2 })
    chart.current = api
    line.current = series
    function applyTheme() {
      const styles = getComputedStyle(element)
      const color = (name: string) => styles.getPropertyValue(name).trim()
      const grid = { color: color('--border') }
      api.applyOptions({
        layout: { background: { color: color('--surface') }, textColor: color('--muted') },
        grid: { vertLines: grid, horzLines: grid },
        rightPriceScale: { borderColor: grid.color },
        timeScale: { borderColor: grid.color },
      })
      series.applyOptions({ color: color('--primary') })
    }
    applyTheme()
    const observer = new MutationObserver(applyTheme)
    observer.observe(element.closest('.theme')!, { attributes: true, attributeFilter: ['data-theme'] })
    api.subscribeCrosshairMove(event => {
      const point = event.seriesData.get(series)
      setCursor(point ? Math.round(Number(point.time) * 1000) : undefined)
    })
    return () => {
      observer.disconnect()
      api.remove()
      chart.current = null
      line.current = null
    }
  }, [])

  useEffect(() => {
    const points = [...(quote.history ?? []), quote]
    const precision = Math.max(2, ...points.map(q => q.price.split('.')[1]?.length ?? 0))
    line.current?.applyOptions({ priceFormat: { type: 'price', precision, minMove: 10 ** -precision } })
    line.current?.setData(points.map(q => ({
      time: Date.parse(q.timestamp) / 1000 as UTCTimestamp,
      value: Number(q.price),
    })))
  }, [quote])

  return (
    <>
      <div className="quote-head">
        <div className="row"><h2>{quote.asset}</h2><span>USD</span></div>
        <div className="last-price">
          <strong>${new Big(quote.price).toFixed()}</strong>
          {first && <span className={change.gt(0) ? 'gain' : change.lt(0) ? 'loss' : ''}>
            {change.gt(0) && '+'}{change.toFixed()} over session window
          </span>}
        </div>
        <div className="row">
          <time dateTime={current.timestamp}>{timestamp(new Date(current.timestamp))} UTC</time>
          {inspected && <strong>${current.price}</strong>}
        </div>
        <div className="row chart-tools">
          <span>Line &middot; Observed quotes</span>
          <button onClick={() => chart.current?.timeScale().fitContent()} disabled={!first}>
            <RotateCcw size={14} /> Fit data
          </button>
        </div>
      </div>
      <div className="plot"><div ref={host} role="img" aria-label={quote.asset + ' observed prices in USD, UTC time'} /></div>
      <div className="chart-note">
        {!first && <p role="status">Waiting for another quote to draw the line.</p>}
        <span>Quotes only. Candles, intervals and volume unavailable.</span>
        <a href="https://www.tradingview.com/">TradingView Lightweight Charts&trade; &copy; 2025 TradingView, Inc.</a>
      </div>
    </>
  )
}
