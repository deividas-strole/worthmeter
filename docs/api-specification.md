# WorthMeter — REST API specification

Status: Approved MVP contract under issue #8 on December 11, 2026. The routes and HTTP contract tests are tracked separately in issue #9.

The API uses JSON over HTTPS in production, with base path `/api/v1` and no user authentication in the MVP. The backend serves normalized financial inputs. Mobile performs DCF calculations locally using the [approved methodology](valuation-methodology.md).

## Endpoints and request limits

| Method and path | Parameters and behavior |
| --- | --- |
| `GET /api/v1/companies/search` | Required `q`, 1–100 characters after trimming. Optional integer `limit`, default 20, range 1–50. Search ticker and company name. Preserve distinct issuer matches for a shared symbol. Return HTTP 200 and an empty `results` array when there are no matches. |
| `GET /api/v1/companies/{ticker}/profile` | Resolve an exact ticker match, optionally narrowed by `cik`. Return company identity, available profile fields, and listing coverage. |
| `GET /api/v1/companies/{ticker}/financials` | Use the profile endpoint's ticker and CIK rules. Return up to 10 annual rows, dated balance and share facts, warnings, and valuation eligibility. |
| `GET /api/v1/market/risk-free-rate` | Return the latest available U.S. Treasury 10-year nominal constant-maturity par yield. |
| `GET /api/v1/health` | Return HTTP 200 and `{"status":"UP"}` when the API process can respond. This liveness check performs no upstream calls and exposes no internal configuration. |

Trim tickers and normalize case. Accept 1–32 characters matching `[A-Z0-9][A-Z0-9.-]{0,31}` after normalization. Preserve periods and hyphens as distinct characters. A CIK is a ten-digit, zero-padded string representing a nonzero issuer ID. If a ticker matches several issuers, HTTP 409 lists the candidates. Retry with the selected result's exact `ticker` and `cik`. A CIK that does not match the ticker returns HTTP 404. A ticker alone is insufficient as a permanent issuer or listing identifier.

## Values, dates, and provenance

- Monetary amounts, share counts, and Treasury yields are JSON strings in plain decimal notation, without separators, currency symbols, or exponents. USD amounts are unscaled. Share counts are whole shares. Rates are percentage points. For example, `"4.25"` means 4.25%, or 0.0425 as a calculation rate.
- A missing or withheld value is JSON `null`. An observed zero is `"0"`. Mobile validates and preserves decimal strings at the API boundary. For example, `"9007199254740993"` must survive serialization exactly. The valuation-engine design will specify arithmetic and conversion before consuming those strings.
- Calendar dates use ISO `YYYY-MM-DD`. Retrieval timestamps use ISO 8601 UTC. A financials response includes `asOf`, the valuation date used for eligibility.
- A reported fact has `amount`, `unit` (`USD` or `shares`), and `provenance`. Provenance includes taxonomy and concept, accession number, form, period dates, filing date, filing URL, source URL, and retrieval timestamp where available. Unknown metadata uses `null`. When filing evidence supports a zero without a raw observation, preserve the filing and public review-source link and leave the absent observation metadata null.
- A derived FCF or FCFE fact carries `amount`, `unit`, and `inputs`, which names its constituent fields in the same annual row. Input facts carry the filing provenance. The median FCFE base identifies the three annual periods that contributed to it.

All company and rate values in the examples below are fictional. URLs under `example.org` are placeholders.

## Search and profile

Search returns company identity and directory freshness. Example for `GET /api/v1/companies/search?q=EXMP`:

```json
{
  "results": [
    {"ticker": "EXMP", "name": "Example Corporation", "cik": "0000000001"}
  ],
  "retrievedAt": "2026-03-01T12:00:00Z",
  "stale": false
}
```

Profile returns the selected identity, nullable `sic`, `industry`, and verified reporting `currency`, listing coverage, and source freshness. Represent SIC as a string. Coverage is `SUPPORTED`, `UNSUPPORTED`, or `UNVERIFIED`. Coverage describes the company and listing. A separate financials eligibility check determines whether there are sufficient verified inputs to value it.

```json
{
  "ticker": "EXMP",
  "name": "Example Corporation",
  "cik": "0000000001",
  "sic": null,
  "industry": null,
  "currency": null,
  "coverage": {
    "status": "UNVERIFIED",
    "reasons": [
      {"code": "UNVERIFIED_LISTING", "message": "Listing coverage has not been verified."}
    ]
  },
  "retrievedAt": {"tickerDirectory": "2026-03-01T12:00:00Z", "submissions": "2026-03-01T12:02:00Z"},
  "stale": false
}
```

## Financials

Return annual rows ordered oldest to newest, with `fiscalYear` when verified and `periodStart` and `periodEnd`. Leave gaps in the series. Show independently valid historical facts even when a row cannot support FCFE. Cash, current long-term debt, and noncurrent long-term debt are separate point-in-time facts with an `asOf` date. Set `totalDebt` to null unless completeness is verified. Keep shares as a separate dated fact with basis `COMMON_POINT_IN_TIME`.

Return `valuationEligibility.supported` and an array of stable reason codes with user-readable messages. Use `warnings` for historical or informational issues that need not block a valid base. Include `valuationInputs` only when trusted backend evidence and the approved normalizer establish both the median FCFE base and verified shares. Otherwise set it to null. Public requests cannot submit or override review evidence. The absence of a production evidence provider can limit live coverage even when verified historical facts are available.

Example of HTTP 200 for a known issuer with usable history and insufficient valuation evidence:

```json
{
  "ticker": "EXMP",
  "cik": "0000000001",
  "asOf": "2026-03-01",
  "currency": "USD",
  "annualCashFlows": [
    {
      "fiscalYear": 2025,
      "periodStart": "2025-01-01",
      "periodEnd": "2025-12-31",
      "operatingCashFlow": {
        "amount": "100000000",
        "unit": "USD",
        "provenance": {
          "taxonomy": "us-gaap",
          "concept": "NetCashProvidedByUsedInOperatingActivities",
          "accessionNumber": "0000000001-26-000001",
          "form": "10-K",
          "periodStart": "2025-01-01",
          "periodEnd": "2025-12-31",
          "filedAt": "2026-02-15",
          "filingUrl": "https://example.org/filings/2025",
          "sourceUrl": "https://example.org/companyfacts",
          "retrievedAt": "2026-03-01T12:03:00Z",
          "reviewSourceUrl": null
        }
      },
      "capitalExpenditures": {
        "amount": "20000000",
        "unit": "USD",
        "provenance": {
          "taxonomy": "us-gaap",
          "concept": "PaymentsToAcquirePropertyPlantAndEquipment",
          "accessionNumber": "0000000001-26-000001",
          "form": "10-K",
          "periodStart": "2025-01-01",
          "periodEnd": "2025-12-31",
          "filedAt": "2026-02-15",
          "filingUrl": "https://example.org/filings/2025",
          "sourceUrl": "https://example.org/companyfacts",
          "retrievedAt": "2026-03-01T12:03:00Z",
          "reviewSourceUrl": null
        }
      },
      "reportedFreeCashFlow": {
        "amount": "80000000",
        "unit": "USD",
        "inputs": ["operatingCashFlow", "capitalExpenditures"]
      },
      "debtProceeds": null,
      "debtRepayments": null,
      "estimatedFcfe": null,
      "warnings": [
        {"code": "UNVERIFIED_FINANCING", "message": "Debt financing flows for this period have not been verified."}
      ]
    }
  ],
  "cashAndEquivalents": null,
  "currentLongTermDebt": null,
  "noncurrentLongTermDebt": null,
  "totalDebt": null,
  "sharesOutstanding": null,
  "valuationEligibility": {
    "supported": false,
    "reasons": [
      {"code": "UNVERIFIED_LISTING", "message": "Listing coverage has not been verified."},
      {"code": "INSUFFICIENT_CONSECUTIVE_YEARS", "message": "Three consecutive eligible annual periods are required."}
    ]
  },
  "valuationInputs": null,
  "retrievedAt": {"submissions": "2026-03-01T12:02:00Z", "companyFacts": "2026-03-01T12:03:00Z"},
  "stale": false,
  "warnings": []
}
```

The next example is the `valuationInputs` object for a **different, eligible** fictional response. In its enclosing response, `valuationEligibility.supported` is true, reasons are empty, and the top-level verified share fact has matching provenance. `sharesOutstanding` below references that verified fact by value, unit, date, and basis. The three base period end dates reference eligible FCFE rows in that response.

```json
{
  "methodVersion": "FCFE_DCF_V1",
  "valuationDate": "2026-03-01",
  "baseFcfe": {
    "amount": "82000000",
    "unit": "USD",
    "periodEnds": ["2023-12-31", "2024-12-31", "2025-12-31"]
  },
  "sharesOutstanding": {
    "amount": "10000000",
    "unit": "shares",
    "asOf": "2026-02-01",
    "basis": "COMMON_POINT_IN_TIME"
  }
}
```

Use stable eligibility codes from the normalization and coverage rules, including `UNSUPPORTED_LISTING`, `UNVERIFIED_LISTING`, `UNVERIFIED_FINANCING`, `INSUFFICIENT_CONSECUTIVE_YEARS`, `STALE_SHARES`, and `UNVERIFIED_SHARE_BASIS`. Preserve relevant gap and conflict warnings such as `MISSING_FILING_CONTEXT`, `INCOMPLETE_ANNUAL_DATA`, and `CONFLICTING_FILING_FACTS`. Clients should use the code for behavior and display the message for context.

## Treasury and health

Treasury is informational and has no effect on valuation eligibility or the user's cost of equity. Retain the actual published observation date for weekends and holidays. Example Treasury response:

```json
{
  "tenor": "10Y",
  "ratePercent": "4.25",
  "observationDate": "2026-03-02",
  "retrievedAt": "2026-03-02T22:00:00Z",
  "source": "US_TREASURY",
  "sourceUrl": "https://home.treasury.gov/resource-center/data-chart-center/interest-rates/pages/xml?data=daily_treasury_yield_curve&field_tdr_date_value=2026",
  "stale": false
}
```

Health response:

```json
{"status":"UP"}
```

## Error responses

All errors contain `code`, `message`, and `requestId`. Ambiguity also includes `details.candidates` with the same identity fields as search. Responses omit stack traces, provider bodies, credentials, and internal configuration.

| HTTP status | Code | Meaning |
| --- | --- | --- |
| 400 | `INVALID_QUERY`, `INVALID_LIMIT`, `INVALID_TICKER`, `INVALID_CIK` | Request validation failed. |
| 404 | `COMPANY_NOT_FOUND` | Unknown ticker or ticker and CIK pair. |
| 409 | `AMBIGUOUS_TICKER` | Multiple exact matches require a CIK selection. |
| 429 | `RATE_LIMITED` | WorthMeter's client-facing request limit was exceeded. Include HTTP `Retry-After` when known. |
| 502 | `UPSTREAM_INVALID_RESPONSE` | The upstream response was unusable. |
| 503 | `UPSTREAM_UNAVAILABLE` | Upstream timed out, is unavailable, throttled the request, or is in cooldown. Include HTTP `Retry-After` when a reliable retry deadline is available. |
| 500 | `INTERNAL_ERROR` | Unexpected internal failure with a generic public message. |

Example HTTP 409:

```json
{
  "code": "AMBIGUOUS_TICKER",
  "message": "Select the company by CIK and retry.",
  "requestId": "example-request-id",
  "details": {
    "candidates": [
      {"ticker": "EXMP", "name": "Example Corporation", "cik": "0000000001"},
      {"ticker": "EXMP", "name": "Example Holdings", "cik": "0000000002"}
    ]
  }
}
```

Example HTTP 503:

```json
{
  "code": "UPSTREAM_UNAVAILABLE",
  "message": "Financial data is temporarily unavailable.",
  "requestId": "example-request-id"
}
```

## Caching, freshness, and public traffic limits

SEC ticker directory, Submissions, and Company Facts use bounded backend caches with a 24-hour lifetime. Treasury uses a two-hour cache. A cache hit keeps the original per-source retrieval timestamp. In responses that use both SEC company feeds, retain distinct `submissions` and `companyFacts` timestamps. Reporting dates and Treasury observation dates describe the source data, independently of cache age.

An explicit refresh repeats the same GET and respects existing cache ages, shared refreshes, upstream rate limits, and cooldowns. The MVP withholds expired data if refresh fails. Successful data responses therefore have `stale: false`. A provider throttle maps to HTTP 503. The HTTP 429 contract is reserved for WorthMeter's own client-facing limit. A numeric public traffic quota and its enforcement point remain deployment decisions.

## Contract verification and evolution

Issue #8 validates the JSON examples in this document. Issue #9 adds HTTP contract tests with mocked upstreams for exact large values, null versus zero, ticker ambiguity, partial history, eligible and ineligible fictional issuers, provenance, cache freshness, and error responses. Any breaking field, unit, or interpretation change requires contract review before implementation.
