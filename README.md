# WorthMeter

**WorthMeter: Stock Fair Value**

What's this stock worth? Free DCF calculator using official SEC data.

WorthMeter is a free educational mobile application that estimates a company's intrinsic value per share using discounted cash flow (DCF) analysis and publicly available financial statements. It does not retrieve live stock prices.

## Planned features

- Search for companies by ticker.
- Explore historical free cash flow.
- View bear, base and bull valuation estimates.
- Adjust growth, discount rate and terminal growth assumptions.
- Learn how DCF works and view the underlying data sources.

## Technology stack

| Component | Technology |
| --- | --- |
| Mobile | React Native, Expo, TypeScript |
| Backend | Java, Spring Boot, Maven |
| Financial data | SEC EDGAR |
| Risk-free rate | US Treasury |
| Initial platform | Android |

## Repository structure

- [backend/](backend/) — financial data API and caching.
- [mobile/](mobile/) — mobile interface and on-device DCF calculations.
- [docs/](docs/) — project and architecture documentation.
- [.github/workflows/](.github/workflows/) — starter build and type checks.

## Project status

The Spring Boot and Expo TypeScript starters are in place. See the component READMEs for local setup. Financial data ingestion, REST endpoints and valuation are planned milestones.

See the [architecture notes](docs/architecture.md) for the proposed API and design.

## Disclaimer

WorthMeter is an educational tool, not investment advice. Valuation estimates depend on assumptions and may differ substantially from market prices. WorthMeter is not affiliated with or endorsed by the SEC or US Treasury.
