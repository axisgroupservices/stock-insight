# Sector Analysis Bot

This project is a Java ADK agent that performs sector-based analysis.

For the full architecture and step-by-step implementation plan, see [IMPLEMENTATION_GUIDE.md](IMPLEMENTATION_GUIDE.md).

The user provides a sector or theme, and Gemini responds using a structured sector framework that includes:

- market structure
- structural tailwinds
- near-term catalysts
- key risks
- metrics to track
- representative public companies
- investor questions to keep in view

It can also rank live top sector names using:

- recent news headlines and sentiment
- current price data
- Yahoo Finance company profile and market data
- optional Finnhub or NewsAPI headline enrichment
- revenue growth and profitability signals

## Requirements

- Java 17+
- Maven 3.9+
- A Gemini API key
- Optional `OPENAI_API_KEY` for OpenAI fallback analysis when Gemini is rate-limited
- Optional `FINNHUB_API_KEY` for richer company news
- Optional `NEWS_API_KEY` for broader headline search

## Setup

1. Put your Gemini API key in `.env`.
2. Optionally add `OPENAI_API_KEY`, `FINNHUB_API_KEY`, or `NEWS_API_KEY`.
3. Load the environment variables:

```bash
source .env
```

## Run the CLI agent

```bash
mvn -Dmaven.repo.local=.m2 compile exec:java -Dexec.mainClass="com.example.agent.AgentCliRunner"
```

Type `quit` to exit.

Example prompts:

- `Analyze semiconductors`
- `Give me a sector view on cybersecurity`
- `What should I monitor in cloud software?`
- `List the supported sectors`
- `What are the top 5 AI stocks right now?`
- `Rank the top 10 semiconductor names using current news and last quarter results`
- `Which cybersecurity stocks look strongest based on recent headlines and earnings?`
- `Build a JSON snapshot for AI, semiconductors, and cybersecurity so I can store it in DynamoDB`
- `Create a sector snapshot payload for cloud software and healthcare with the top 5 names in each`

## Run the ADK web UI

The project already includes the ADK dev UI dependency from the quickstart, so you can run:

```bash
mvn -Dmaven.repo.local=.m2 compile exec:java \
  -Dexec.mainClass="com.google.adk.web.AdkWebServer" \
  -Dexec.args="--adk.agents.source-dir=target --server.port=8000"
```

Then open [http://localhost:8000](http://localhost:8000).

## Live Ranking Notes

Live sector ranking now uses:

- Yahoo Finance chart data for prices and technical inputs
- Yahoo Finance quote summary data for company profile and available fundamentals
- Finnhub company news when `FINNHUB_API_KEY` is set
- NewsAPI headlines when `NEWS_API_KEY` is set
- Yahoo Finance search/news as a fallback headline source
- Gemini for the primary LLM ranking and OpenAI as an optional fallback when `OPENAI_API_KEY` is configured

Practical limitations:

- Yahoo Finance is unofficial, so it is useful for prototyping but should be wrapped behind provider interfaces for production.
- Finnhub, Polygon, Tiingo, NewsAPI, and SEC EDGAR can be added behind the same provider layer as the product matures.
- The ranking itself is deterministic, but the final explanation is still Gemini synthesis layered on top of the live data.
- The LLM fallback order is configured Gemini model, `gemini-2.5-flash`, OpenAI `OPENAI_MODEL`, OpenAI `gpt-5-mini`, then deterministic fallback.
- This is decision support, not personalized financial advice.

## JSON Snapshot Export

You can also export batch sector analysis as JSON for DynamoDB or UI use.

CLI example:

```bash
source .env
mvn -q -Dmaven.repo.local=.m2 compile exec:java \
  -Dexec.mainClass="com.example.agent.SectorSnapshotCliRunner" \
  -Dexec.args="artificial intelligence,semiconductors,cybersecurity 5"
```

That prints a JSON document containing:

- snapshot metadata
- one ranked sector report per requested sector
- company-level news, profitability, growth, and available fundamental context
- limitations for the batch run

## Run the JSON API

The project also includes a lightweight HTTP API for the UI.

```bash
source .env
mvn -q -Dmaven.repo.local=.m2 compile exec:java \
  -Dexec.mainClass="com.example.agent.api.SectorSnapshotApiServer" \
  -Dexec.args="8181"
```

Health check:

```bash
curl http://localhost:8181/health
```

Analyzed sector snapshot:

```bash
curl "http://localhost:8181/api/sector-snapshot?sectors=artificial%20intelligence,semiconductors&limit=5"
```

The API response includes:

- `generatedAt`
- ranked companies per sector
- quote, news, overview, and available fundamentals
- deterministic `technicalIndicators`
- deterministic score and rationale
- Gemini-generated `llmAnalysis` with ranking feedback, action labels, suggested position sizing, risks, and data gaps

Use `llm=false` to return deterministic data only:

```bash
curl "http://localhost:8181/api/sector-snapshot?sectors=semiconductors&limit=2&llm=false"
```

## DynamoDB Persistence

Create a simple table with a string partition key and sort key:

```bash
aws dynamodb create-table \
  --table-name SectorOpportunitySnapshots \
  --attribute-definitions AttributeName=pk,AttributeType=S AttributeName=sk,AttributeType=S \
  --key-schema AttributeName=pk,KeyType=HASH AttributeName=sk,KeyType=RANGE \
  --billing-mode PAY_PER_REQUEST
```

Configure the API:

```bash
export DYNAMODB_SNAPSHOT_TABLE=SectorOpportunitySnapshots
export AWS_REGION=us-east-1
```

Persist a one-off API response:

```bash
curl "http://localhost:8181/api/sector-snapshot?sectors=semiconductors&limit=2&refresh=true"
```

By default, `/api/sector-snapshot` tries to read the latest saved DynamoDB snapshot for the requested sector set and limit. Use `refresh=true` when you want to generate a fresh snapshot and overwrite the latest saved item.

Each item stores:

- `pk`: default `SECTOR_SNAPSHOT`
- `sk`: stable latest key, for example `LATEST#sectors=semiconductors#limit=2`
- `generatedAt`
- `source`
- `snapshotType`
- `sectors`
- `payloadJson`, the full JSON output for UI/history replay

This table stores only the latest snapshot per sector/limit combination. If historical snapshots are needed later, add a separate history table or a second write path with timestamped sort keys.

## Rotating Long-Term Refresh

For long-term monitoring, use the rotation runner so each run refreshes only one sector and advances the pointer for next time.

CLI example:

```bash
source .env
mvn -q -Dmaven.repo.local=.m2 compile exec:java \
  -Dexec.mainClass="com.example.agent.SectorRotationCliRunner" \
  -Dexec.args="artificial intelligence,semiconductors,cybersecurity,cloud software 3"
```

This will:

- pick one sector from the configured list
- build a snapshot only for that sector
- store the next rotation index in `.cache/sector-rotation-state.json`
- move to the next sector on the following run

Recommended free-tier pattern:

- run once per day
- keep `perSectorLimit` at `2` or `3`
- rely on cache to enrich repeated runs over time

## Seeded Sector Coverage

The current framework has seeded sector templates for:

- Artificial Intelligence
- Semiconductors
- Cybersecurity
- Cloud Software
- Healthcare
- Energy
- Financials
- Industrials
- Consumer Internet
- Defense

If the user asks for another sector, the bot falls back to a generic sector-analysis framework instead of failing.
