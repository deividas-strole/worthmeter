# WorthMeter — REST API specification

Status: draft contract for review, not implemented. JSON over HTTPS in production. Base path /api/v1. No user authentication initially. The backend serves normalized financial inputs; mobile calculates DCF locally.

## Endpoints

| Method | Path | Purpose |
| --- | --- | --- |
| GET | /api/v1/companies/search?q=NVDA | Search company names and tickers |
| GET | /api/v1/companies/{ticker}/profile | Resolve company and identify supported coverage |
| GET | /api/v1/companies/{ticker}/financials | Annual financial facts and valuation eligibility |
| GET | /api/v1/market/risk-free-rate | US Treasury 10-year yield |
| GET | /api/v1/health | Basic service health; no internal details |

Validate query length, symbols and optional limits. Preserve punctuation used in valid tickers and perform unambiguous normalization. Proposed search limit 20 (maximum 50). CIK is a zero-padded string; ticker is not a permanent company identifier. Use CIK plus class/symbol context for caches when appropriate.

## Illustrative search response

All examples are fictional contract fixtures, not real financial information.

    {
      "results": [
        {
          "ticker": "EXMP",
          "name": "Example Corporation",
          "cik": "0000000001"
        }
      ]
    }

Profile response includes ticker, name, CIK, industry/SIC if available, currency and supported status/reason. Unknown ticker returns 404; an unsupported known company remains distinguishable.

## Illustrative financials response

    {
      "ticker": "EXMP",
      "cik": "0000000001",
      "currency": "USD",
      "annualCashFlows": [
        {
          "fiscalYear": 2025,
          "periodStart": "2025-01-01",
          "periodEnd": "2025-12-31",
          "operatingCashFlow": 100000000,
          "capitalExpenditures": 20000000,
          "reportedFreeCashFlow": 80000000,
          "debtProceeds": 12000000,
          "debtRepayments": 10000000,
          "estimatedFcfe": 82000000,
          "source": {
            "form": "10-K",
            "filedAt": "2026-02-15",
            "accessionNumber": "0000000001-26-000001",
            "url": null
          }
        }
      ],
      "sharesOutstanding": {
        "value": 10000000,
        "asOf": "2026-02-01",
        "basis": "COMMON_POINT_IN_TIME"
      },
      "cashAndEquivalents": null,
      "totalDebt": null,
      "valuationEligibility": {
        "supported": false,
        "reasons": ["ILLUSTRATIVE_INSUFFICIENT_HISTORY"]
      },
      "retrievedAt": "2026-03-01T12:00:00Z",
      "stale": false,
      "warnings": []
    }

Amounts are unscaled USD, share counts are counts, and missing fields are null rather than zero. Define safe numeric serialization and mobile precision policy before finalizing the schema. Each actual fact needs source metadata (concept, unit, accession, period, filing date and source link); the abbreviated example groups provenance for readability only. Cash/debt point-in-time facts, if included, need separate as-of dates and sources. Keep annual series ordered oldest to newest; do not invent missing fiscal years. Eligibility and data-quality reasons should have stable codes and human-readable messages. The final valuation input fields depend on approved methodology.

## Illustrative Treasury response

    {
      "tenor": "10Y",
      "ratePercent": 4.25,
      "observationDate": "2026-03-02",
      "retrievedAt": "2026-03-02T22:00:00Z",
      "source": "US_TREASURY",
      "stale": false
    }

ratePercent uses percentage points (4.25 means 4.25%); calculation code converts to 0.0425. Do not fabricate rates for weekends or holidays. Preserve the latest available observation date and source URL.

## Error responses

    {
      "code": "UPSTREAM_UNAVAILABLE",
      "message": "Financial data is temporarily unavailable.",
      "requestId": "example-request-id"
    }

| HTTP status | Meaning |
| --- | --- |
| 400 | Invalid ticker, query or parameters |
| 404 | Unknown company |
| 429 | Client request limit exceeded |
| 502 / 503 | Upstream data failure or temporary service unavailability |
| 500 | Unexpected internal failure |

Known companies with insufficient or unsupported data may return 200 with eligibility false and available historical facts. No stack traces, internal secrets or raw upstream errors in client responses.

## Caching and upstream policy

Proposed ticker directory cache: 24 hours; company facts: up to 24 hours; Treasury rates: several hours, respecting publication schedule. Use bounded caches, deduplicate concurrent requests, rate-limit centrally and expose stale metadata if an approved stale fallback is used. Configure a descriptive SEC User-Agent and enforce the SEC's fair-access policy. Client refresh does not bypass upstream protections. Cache duration, client limits, stale retention, response schema and numeric representation require review.

## Testing and contract evolution

Mock upstream requests, test invalid and missing facts, normalize fiscal periods, validate serialized DTOs and run mobile contract fixtures. Document breaking changes and avoid silently changing units or financial definitions.
