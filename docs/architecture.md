# WorthMeter architecture

## Scope

Free educational stock fair-value calculator. No live stock prices, account registration, advertising or subscriptions in the initial release.

## Data flow

1. Mobile application sends a ticker or company search request to the backend.
2. The backend resolves the ticker to a CIK and retrieves SEC financial data, using a descriptive User-Agent and centralized caching and rate limiting.
3. The backend normalizes annual reporting periods, currency, cash flows, share counts and other required inputs.
4. The mobile application calculates scenario valuations locally and updates the results as assumptions change.

## Proposed API

- GET /api/v1/companies/search?q=NVDA
- GET /api/v1/companies/NVDA/financials
- GET /api/v1/companies/NVDA/profile
- GET /api/v1/market/risk-free-rate

## Data sources

- SEC ticker mapping: https://www.sec.gov/files/company_tickers.json
- SEC Company Facts: https://data.sec.gov/api/xbrl/companyfacts/
- SEC API guidance: https://www.sec.gov/search-filings/edgar-application-programming-interfaces
- US Treasury rates: https://home.treasury.gov/resource-center/data-chart-center/interest-rates

## Valuation safeguards

The backend determines eligibility and supplies the verified median FCFE base and point-in-time shares. The mobile valuation module validates those inputs and calculates five-year equity DCF scenarios at the user-adjustable cost of equity. It requires a minimum two-percentage-point spread over terminal growth. Financial amounts stay in decimal form through calculation, and the display value is rounded to cents. See the [approved methodology](valuation-methodology.md) for coverage and [mobile README](../mobile/README.md) for precision and verification.

## Infrastructure

No database initially. Use a bounded backend cache and request timeouts. Keep credentials, signing keys and environment files outside Git. The starter CI workflow checks the backend build and mobile TypeScript and Android JavaScript bundle.
