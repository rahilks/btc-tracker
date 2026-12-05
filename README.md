# BTC Tracker (Android)

A Jetpack Compose app that plots the Bitcoin price in real time, as a line or as candlesticks,
with pinch-to-zoom and light/dark themes.

| Line: 1D | Touch to scrub | Pinch to zoom (1Y) | Light mode (All time) |
|:---:|:---:|:---:|:---:|
| <img src="docs/screenshots/line-1d.png" width="200"> | <img src="docs/screenshots/line-scrub.png" width="200"> | <img src="docs/screenshots/line-zoomed.png" width="200"> | <img src="docs/screenshots/light-line-all.png" width="200"> |
| **Candles: 1D (hourly)** | **Touch for OHLC** | **Pinch to zoom (1M, 4-hour)** | **Light mode (6M, daily)** |
| <img src="docs/screenshots/candles-1d.png" width="200"> | <img src="docs/screenshots/candles-scrub.png" width="200"> | <img src="docs/screenshots/candles-zoomed.png" width="200"> | <img src="docs/screenshots/light-candles-6m.png" width="200"> |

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
- **Zoom**: pinch on either chart to zoom into a stretch of time (down to 12 points or candles),
  drag with one finger to pan, and double-tap or press **Reset zoom** to see the whole range again.
  The price axis and the Low/High under the chart fit what is on screen. Zoom resets when you
  change range or chart type.
- **Light / dark mode**: the sun/moon button in the top-right corner switches theme. The app follows
  the phone's setting until you pick one, then remembers your choice.
- Shows the change over the selected range, plus the high and low of what is on screen.

## Build & run

Requires JDK 17+ and the Android SDK (compileSdk 36).

```bash
./gradlew testDebugUnitTest          # unit tests: parsing, candles, zoom maths, ViewModel
./gradlew connectedDebugAndroidTest  # on a device: pinch/pan/double-tap zoom and theme switching
./gradlew installDebug               # install on a connected device/emulator
```

The README screenshots come from an instrumented test that drives the app with live data. To
regenerate them on a connected device:

```bash
./gradlew installDebug installDebugAndroidTest
adb shell am instrument -w -e screenshots true -e class com.rahil.btctracker.ReadmeScreenshots \
  com.rahil.btctracker.test/androidx.test.runner.AndroidJUnitRunner
adb pull /sdcard/Android/data/com.rahil.btctracker/files/screenshots/
```

## Code

| File | Purpose |
|---|---|
| `BtcApi.kt` | HTTP + JSON parsing for the price, chart and OHLC endpoints |
| `PriceRange.kt` | The five ranges and how each maps to the API |
| `Candle.kt` | OHLC model, candle periods, aggregation, live-candle merging |
| `CandleChart.kt` | Canvas candlestick chart with scrubbing |
| `BtcViewModel.kt` | Live polling, history loading, UI state |
| `PriceChart.kt` | Canvas line chart with gradient fill |
| `ChartGestures.kt` | Zoom window maths; pinch/pan, scrub and double-tap gestures shared by both charts |
| `Theme.kt` | Light and dark palettes, saved theme choice, sun/moon toggle |
| `MainActivity.kt` | The app (theme + screen) and the screen itself |
