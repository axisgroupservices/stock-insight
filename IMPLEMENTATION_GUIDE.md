# Implementation Guide

This guide combines the current Java ADK sector bot, the live data snapshot work, and the planned single-stock analyzer flow.

The core idea is simple:

- Tools collect facts and calculate repeatable metrics.
- Gemini synthesizes those facts into analyst-style conclusions.
- Snapshots are stored as JSON so DynamoDB and the UI can show exactly what the bot saw.

## 1. Current State

The project already includes:

- A Java ADK agent: `SectorAnalysisAgent`
- Static sector frameworks: `SectorFrameworkService`
- Yahoo Finance market data client: `YahooFinanceClient`
- Optional news enrichment through Finnhub and NewsAPI environment keys
- Sector ranking service: `SectorOpportunityService`
- JSON snapshot export: `SectorSnapshotService`
- Rotating sector refresh: `SectorRotationService`

Current capabilities:

- Analyze a sector structurally.
- Rank top names in supported sectors.
- Pull current price, price history, company profile, available fundamentals, and recent news.
- Produce JSON snapshots for DynamoDB/UI.
- Rotate sector refreshes so long-term monitoring is paced and cache-friendly.

## 2. Target Architecture

Use the following division of responsibility.

Tools should do:

- Resolve company names to tickers.
- Fetch stock price history.
- Compute technical indicators.
- Fetch fundamentals and latest quarterly data.
- Fetch recent news and filings.
- Compute risk and buyability metrics.
- Build stable JSON snapshots.

Gemini should do:

- Explain why the setup is attractive or risky.
- Classify news as positive, negative, mixed, temporary, or structural.
- Compare stocks inside a sector.
- Summarize what changed since the last run.
- Produce final UI copy and recommendation rationale.

Do not ask Gemini to calculate RSI, MACD, drawdown, volatility, or liquidity. Those belong in code.

## 3. Data Flow

For a sector snapshot:

1. User or scheduler provides a sector list.
2. Rotation service chooses the next sector.
3. Universe service picks candidate stocks.
4. Yahoo Finance client fetches cached or live price/company data.
5. Ranking service computes scores.
6. Snapshot service emits JSON.
7. DynamoDB stores the JSON.
8. UI reads DynamoDB and displays ranked cards.

For a single-stock analysis:

1. User enters a ticker or company name, such as `Netflix`.
2. Resolver maps it to `NFLX`.
3. Price tool fetches OHLCV history.
4. Technical tool computes RSI, MACD, SMA, EMA, volume trend, volatility, drawdown, and gap risk.
5. Fundamentals tool fetches revenue, EPS, margins, cash flow, debt, and latest quarter performance.
6. News/search tool gathers current headlines and company context.
7. Gemini synthesizes the final buyability view.
8. Snapshot is saved for history and UI display.

## 4. Buyability Model

A stock is buyable only when business quality, setup, and risk line up.

Suggested deterministic categories:

- `Highly Buyable`
- `Buyable With Risk`
- `Watch Only`
- `Avoid`

Suggested score inputs:

- Technical trend score
- Momentum score
- Liquidity score
- Volatility score
- Drawdown score
- Gap-risk score
- Fundamental quality score
- Growth score
- News/catalyst score
- Valuation stress score

Suggested hard filters:

- Minimum share price
- Minimum average dollar volume
- Minimum market cap
- Maximum drawdown from one-year high
- Maximum annualized volatility
- Maximum recent gap risk
- Exclude OTC or fragile listings unless explicitly requested

## 5. MCP Tool Plan

Build or expose tools with this shape:

- `resolveTicker(nameOrTicker)`
- `getStockUniverse(universe, sector, limit)`
- `getPriceHistory(symbol, period)`
- `getTechnicalIndicators(symbol, period)`
- `getMarketProfile(symbol)`
- `getFundamentals(symbol)`
- `getRecentNews(symbol, limit)`
- `getRiskProfile(symbol)`
- `classifyNewsCatalysts(symbol)`
- `screenStock(symbol)`
- `buildStockSnapshot(symbol)`
- `buildSectorSnapshot(sectors, perSectorLimit)`
- `buildNextScheduledSectorSnapshot(sectors, perSectorLimit)`

The current Java ADK `FunctionTool` methods are equivalent to local tools. If you later move these behind a separate MCP server, keep the same method boundaries and JSON contracts.

## 6. DynamoDB JSON Shape

Recommended sector item:

```json
{
  "pk": "SECTOR#artificial-intelligence",
  "sk": "SNAPSHOT#2026-04-26T10:00:00Z",
  "snapshotType": "sector-opportunity-batch",
  "generatedAt": "2026-04-26T10:00:00Z",
  "sector": "Artificial Intelligence",
  "rankedCompanies": [],
  "limitations": []
}
```

Recommended single-stock item:

```json
{
  "pk": "STOCK#NFLX",
  "sk": "SNAPSHOT#2026-04-26T10:00:00Z",
  "symbol": "NFLX",
  "companyName": "Netflix",
  "buyabilityLabel": "Buyable With Risk",
  "technicalIndicators": {},
  "riskProfile": {},
  "fundamentals": {},
  "recentNews": [],
  "geminiAnalysis": {
    "verdict": "",
    "whyNow": "",
    "mainRisk": "",
    "whatWouldConfirm": "",
    "whatWouldInvalidate": ""
  }
}
```

## 7. Step-By-Step Build Plan

1. Finish the sector snapshot pipeline.
   Current status: mostly complete.

2. Add `TickerResolverService`.
   It should accept `Netflix`, `netflix`, or `NFLX` and return a normalized ticker plus company name.

3. Add `PriceHistoryService`.
   Fetch OHLCV data. Use a provider with enough quota for daily monitoring.

4. Add `TechnicalIndicatorService`.
   Compute RSI, MACD, MACD signal, MACD histogram, SMA, EMA, average volume, one-year high, drawdown, volatility, and gap risk.

5. Add `RiskProfileService`.
   Port the deterministic rules from the Python script: price floor, liquidity floor, market-cap floor, OTC detection, drawdown, spread proxy, volatility, and gap risk.

6. Add `SingleStockSnapshotService`.
   Combine ticker resolution, price history, technicals, fundamentals, news, and risk profile into one JSON object.

7. Add a Gemini-facing tool: `analyzeStock(nameOrTicker)`.
   The tool returns structured data. Gemini writes the final verdict and explanation.

8. Add news catalyst classification.
   Gemini should label each headline as positive, negative, mixed, temporary, structural, thesis-confirming, or thesis-breaking.

9. Add DynamoDB writer.
   Start with a simple `putItem` writer for finished snapshots. Keep raw provider responses in cache, not necessarily in DynamoDB.

10. Build the UI against DynamoDB snapshots.
    The UI should never call the market-data provider directly. It should display the latest stored snapshot and historical changes.

## 8. Free-Tier Operating Plan

Free and unofficial market-data sources are useful for prototyping, but broad real-time scanning should be paced and cached.

Use this pattern:

- Run one sector per day.
- Keep `perSectorLimit` at `2` or `3`.
- Let `.cache/market-data` reuse previous responses.
- Use `.cache/sector-rotation-state.json` to rotate sectors.
- Store finished snapshots in DynamoDB.
- Let the UI read DynamoDB, not live data.

Recommended command:

```bash
source .env
mvn -q -Dmaven.repo.local=.m2 compile exec:java \
  -Dexec.mainClass="com.example.agent.SectorRotationCliRunner" \
  -Dexec.args="artificial intelligence,semiconductors,cybersecurity,cloud software 3"
```

## 9. Production Improvements

For a stronger long-term investment bot, add:

- SEC EDGAR filings and insider transaction parsing
- Earnings transcript summaries
- Analyst estimate revisions
- Valuation bands versus five-year history
- Sector-relative scoring
- Historical thesis-change tracking
- Backtesting of score buckets
- Portfolio-aware position sizing
- DynamoDB snapshot versioning
- A scheduled job using EventBridge or cron

## 10. Recommended Next Implementation

The next best code step is the single-stock analyzer:

1. `resolveTicker`
2. `getTechnicalIndicators`
3. `getRiskProfile`
4. `buildStockSnapshot`
5. `analyzeStock` ADK tool

That unlocks prompts like:

- `Analyze Netflix`
- `Is NFLX buyable right now?`
- `Give me the technical setup and risks for NVDA`
- `Build a DynamoDB-ready snapshot for MSFT`
