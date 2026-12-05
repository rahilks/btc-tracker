# BTC Tracker (Android)

A Jetpack Compose app that plots the Bitcoin price in real time, as a line or as candlesticks.

| Line: 1D | Line: touch to scrub | Line: 1Y | Line: All time |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/line-1d.png" width="200"> | <img src="docs/screenshots/line-scrub.png" width="200"> | <img src="docs/screenshots/line-1y.png" width="200"> | <img src="docs/screenshots/line-all.png" width="200"> |
| **Candles: 1D (hourly)** | **Candles: touch for OHLC** | **Candles: 1M (4-hour)** | **Candles: All time (monthly)** |
| <img src="docs/screenshots/candles-1d.png" width="200"> | <img src="docs/screenshots/candles-scrub.png" width="200"> | <img src="docs/screenshots/candles-1m.png" width="200"> | <img src="docs/screenshots/candles-all.png" width="200"> |

## Features

- **Live price**: polled every 15 s from CoinMarketCap's public simple-price endpoint
  `https://pro-api.coinmarketcap.com/public-api/v1/simple/price?ids=1` (no API key needed).
- **History**: 1D, 1M, 6M, 1Y and All-time charts from CoinMarketCap's public chart endpoint
  (`api.coinmarketcap.com/data-api/v3/cryptocurrency/detail/chart`). That endpoint has no 6-month
  range, so 6M fetches 1Y and keeps the last 183 days. History refreshes every 5 minutes, and the
  live price is appended as the newest point.
- **Candlesticks**: switch between **Line** and **Candles** at the top. Candles use real OHLC data
  from CoinMarketCap's historical endpoint (`data-api/v3/cryptocurrency/historical`), sized per range:

  | Range | Candle size | Built from |
  |---|---|---|
  | 1D | 1 hour (24) | hourly OHLC |
  | 1M | 4 hours (~180) | hourly OHLC |
  | 6M | 1 day (~183) | daily OHLC |
  | 1Y | 1 week (~52) | daily OHLC |
  | All | 1 month (~197) | daily OHLC, fetched in 700-day windows (the endpoint returns at most ~730 candles per request) and cached for an hour |

  The live price updates the newest candle as it forms, and opens a new one when a period rolls over.
  Periods are aligned in UTC; weeks start on Monday.
- **Touch to scrub**: tap, or long-press and drag, on the chart to see the price at any point,
  or a candle's open/high/low/close.
- Shows the change over the selected range, plus the range's high and low.

## Build & run

Requires JDK 17+ and the Android SDK (compileSdk 36).

```bash
./gradlew testDebugUnitTest   # unit tests (parsing, candles, range trimming, ViewModel)
./gradlew installDebug        # install on a connected device/emulator
```

## Code

| File | Purpose |
|---|---|
| `BtcApi.kt` | HTTP + JSON parsing for the price, chart and OHLC endpoints |
| `PriceRange.kt` | The five ranges and how each maps to the API |
| `Candle.kt` | OHLC model, candle periods, aggregation, live-candle merging |
| `CandleChart.kt` | Canvas candlestick chart with scrubbing |
| `BtcViewModel.kt` | Live polling, history loading, UI state |
| `PriceChart.kt` | Canvas line chart with gradient fill; shared scrub gestures |
| `MainActivity.kt` | The screen |
