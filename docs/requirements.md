# WorthMeter — Product requirements

Status: MVP specification, subject to owner review.

## Product identity

- Name: WorthMeter
- Google Play title: WorthMeter: Stock Fair Value
- Short description: What's this stock worth? Free DCF calculator using official SEC data.
- Purpose: help users understand discounted cash flow valuation using reported financials and adjustable assumptions.
- Platform: Android first; iOS and web are possible later.
- Free, no registration, ads or subscriptions. No live stock price retrieval or trading integrations.

## Functional requirements

| ID | Requirement | Acceptance criteria |
| --- | --- | --- |
| FR-01 | Company search | Search by ticker or company name, select an unambiguous result, show ticker/name and handle no matches. |
| FR-02 | Financial history | Display up to 10 annual periods of operating cash flow, capex and reported free cash flow; target at least five when available. Label currency, units and fiscal periods; identify gaps rather than filling them. |
| FR-03 | Valuation | Show per-share bear, base and bull estimates with their assumptions and valuation date, only when inputs pass validation. Label results estimates, not prices or predictions. |
| FR-04 | Assumptions | Adjust forecast growth, discount rate and terminal growth using accessible sliders or numeric inputs. Recalculate locally without network requests; reject invalid assumptions. Allow reset to documented defaults. |
| FR-05 | Methodology | Explain DCF, cash-flow definition, discount rate, terminal value, sources and limitations in plain language; distinguish optional CAPM education from implemented calculations. |
| FR-06 | Data provenance | Show filing date, period, currency, relevant source links, last refresh time and data-quality warnings. |
| FR-07 | Error handling | Distinguish unknown ticker, insufficient data, unsupported company, unavailable source and network errors. Offer retry without fabricating results. |
| FR-08 | Disclaimer | Display educational disclaimer on valuation and methodology screens. Do not display buy/sell advice or imply SEC endorsement. |
| FR-09 | Refresh | Allow explicit refresh of company data through the backend, subject to cache and rate limiting. Clearly mark cached/stale data. |

## MVP coverage

Proposed initial coverage: US-listed, non-financial operating companies reporting in USD under US GAAP, with enough reliable annual data and a compatible share structure. The SEC ticker directory can contain entities outside that coverage; search results are not a guarantee that valuation is supported. Exclude banks, insurers, REITs, funds, unsupported multi-class structures and companies whose cash-flow or share data cannot support the selected model. Negative or volatile cash flows require validation; no unreliable valuation is shown.

## Nonfunctional requirements

- Centralized backend: no direct SEC calls from each phone.
- Responsive local calculations; chart and sliders remain usable after a successful data load.
- Backend: bounded cache, upstream request timeouts, fair-access rate limiting and meaningful error responses.
- Privacy: no accounts, advertising or unnecessary tracking; disclose actual network and logging behavior before release.
- Security: HTTPS in production, input validation, no secrets in app or Git, public endpoint abuse protection.
- Reliability: preserve data provenance, distinguish missing values from zero, no silent data substitutions.
- Accessibility: legible text, screen-reader labels, sufficient contrast, and numeric labels for all valuation scenarios.
- Testing: deterministic financial fixtures, backend unit/integration tests and mobile calculation tests.
- Google Play: verify current store requirements, declarations, privacy policy, release signing and testing eligibility before publishing.

## Out of scope for v1

Market quotes, automatic beta and market-implied WACC, broker integrations, portfolio management, trading alerts, AI-generated investment advice, paid market APIs, user accounts and databases.

## Open decisions

Approve the valuation model, forecast horizon, default assumption policy, eligibility thresholds, share-class policy, display rounding, cache configuration, package identifier, branding assets and release hosting before relevant implementation. See valuation-methodology.md and api-specification.md for proposals.
