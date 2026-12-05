# BTC Tracker (Android)

A Jetpack Compose app that plots the Bitcoin price in real time.

- **Live price**: polled every 15 s from CoinMarketCap's public simple-price endpoint
  `https://pro-api.coinmarketcap.com/public-api/v1/simple/price?ids=1` (no API key needed).
- **History**: 1D, 1M, 6M, 1Y and All-time charts from CoinMarketCap's public chart endpoint
  (`api.coinmarketcap.com/data-api/v3/cryptocurrency/detail/chart`). That endpoint has no 6-month
  range, so 6M fetches 1Y and keeps the last 183 days. History refreshes every 5 minutes, and the
  live price is appended as the newest point.
- **Touch to scrub**: tap, or long-press and drag, on the chart to see the price at any point.
- Shows the change over the selected range, plus the range's high and low.

## Build & run

Requires JDK 17+ and the Android SDK (compileSdk 36).

```bash
./gradlew testDebugUnitTest   # unit tests (parsing, range trimming, ViewModel)
./gradlew installDebug        # install on a connected device/emulator
```

## Code

| File | Purpose |
|---|---|
| `BtcApi.kt` | HTTP + JSON parsing for both endpoints |
| `PriceRange.kt` | The five ranges and how each maps to the API |
| `BtcViewModel.kt` | Live polling, history loading, UI state |
| `PriceChart.kt` | Canvas line chart with gradient fill and scrubbing |
| `MainActivity.kt` | The screen |
