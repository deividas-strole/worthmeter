# WorthMeter Backend

Java 21 and Spring Boot 4.2.0, with Maven 3.10.2 pinned by the Maven Wrapper.

Responsibilities:
- Resolve company tickers to SEC CIK identifiers.
- Retrieve, normalize and cache SEC EDGAR financial statements.
- Retrieve the US Treasury 10-year yield.
- Validate financial data and expose provenance and reporting dates.
- Serve normalized JSON to the mobile application.

## Local setup

From this directory in PowerShell, set `JAVA_HOME` to your JDK 21 directory if needed:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
.\mvnw.cmd verify
.\mvnw.cmd spring-boot:run
```

The backend listens on port 8080 by default. Use `/api/v1/health` for liveness. A request to `/` returns HTTP 404. Automated tests use mocked providers. On macOS or Linux, use `bash ./mvnw` with the same goals.

## SEC ticker directory

Set `WORTHMETER_SEC_USER_AGENT` to your application or organization name followed by a real contact email before using the directory service. The service refuses to send an SEC request without that setting.

`SecTickerDirectory` reads the [SEC ticker mapping](https://www.sec.gov/files/company_tickers.json). It uppercases symbols while preserving punctuation and formats CIKs as ten-digit strings. Search prioritizes exact ticker matches, then ticker prefixes, company name prefixes, and company name substrings. Exact lookup returns all matches when a symbol is ambiguous. Directory matches indicate a listing in the SEC file.

The backend caches one validated directory of at most 50,000 rows for 24 hours per instance. Concurrent callers share a refresh. Expired data is withheld if refresh fails, and another refresh can be attempted after a 30-second cooldown, subject to SEC `Retry-After`. The shared client spaces requests at 200 ms, uses a five-second connection timeout and ten-second request timeout, and makes at most three attempts for transient failures. Deployments with multiple instances must coordinate their aggregate limit per [SEC fair-access guidance](https://www.sec.gov/about/developer-resources).

The search endpoint uses this service and its cache.

## SEC submissions and Company Facts

`SecCompanyDataService` takes a ten-digit CIK from the ticker directory and fetches [EDGAR Submissions and Company Facts](https://www.sec.gov/search-filings/edgar-application-programming-interfaces). Each result carries the company name, source URL, retrieval timestamp, and the original JSON. This preserves SEC filing accessions, filing and reporting dates, units, and fact values for later processing. Submissions includes recent filings and the SEC's references to older files.

Both feeds share the ticker directory's SEC HTTP client and request protections. They share one least-recently-used cache capped at 32 entries and 16 million JSON characters per backend instance. Successful results expire after 24 hours. Failed lookups have a 30-second cooldown, subject to SEC `Retry-After`, and expired data is withheld. These clients are internal.

`SecFactExtractor` reads observations for caller-specified taxonomy and concept pairs from a Company Facts document, such as US GAAP operating cash flow or DEI common shares outstanding. It retains separate observations for each reported unit, period and filing, including amendments. Amounts use `BigDecimal` and a missing amount remains null. An absent concept yields no observations. Filing accessions and dates, source URL, CIK and retrieval time travel with the observation.

## Annual financial normalization

`CompanyFinancialsService.load(cik, listing, asOf, evidence)` is the internal entry point. It uses current Submissions filing metadata and Company Facts. Annual selections use matching fiscal dates, USD amounts reported under US GAAP, and a single supported filing accession. The service returns up to ten annual periods and reasons for missing data. An annual period with no verified dates or usable facts appears as a gap between returned rows or as an incomplete-history flag. Submissions archive files are outside this implementation.

| Observation | Initial concept |
| --- | --- |
| Operating cash flow | `us-gaap:NetCashProvidedByUsedInOperatingActivities` |
| Capex | `us-gaap:PaymentsToAcquirePropertyPlantAndEquipment` |
| Long-term debt proceeds and repayments | `us-gaap:ProceedsFromIssuanceOfLongTermDebt` and `us-gaap:RepaymentsOfLongTermDebt` |
| Point-in-time cash and debt | `us-gaap:CashAndCashEquivalentsAtCarryingValue`, `us-gaap:LongTermDebtCurrent`, and `us-gaap:LongTermDebtNoncurrent` as separate amounts |
| Point-in-time common shares | `dei:EntityCommonStockSharesOutstanding` |

The selected payment and proceeds concepts use nonnegative magnitudes. This mapping accepts those magnitudes as supplied and flags unexpected negative observations for review. A financing review must establish that these debt concepts cover the applicable flows without overlap or document an explicit zero. A listing review establishes coverage, and a share review ties the share count and corporate-action check to the listing, filing, and applicable dates. Without this evidence, the service withholds the affected FCFE, verified share count, or valuation base. No review evidence for real companies is bundled.

### Representative filing checks

The table records manual filing values in millions of USD except for point-in-time share counts. FCF was recalculated directly from the two cash-flow statement lines.

| Filing and annual period end | CFO | Capex outflow | CFO minus capex | Cover-page shares and date |
| --- | ---: | ---: | ---: | --- |
| Apple 2025 10-K, September 27, 2025 | 111,482 | 12,715 | 98,767 | 14,776,353,000 on October 17, 2025 |
| Microsoft 2025 10-K, June 30, 2025 | 136,162 | 64,551 | 71,611 | 7,433,166,379 on July 24, 2025 |

Apple reported term-debt proceeds of 4,481 and repayments of 10,932, with a separate net commercial-paper repayment of 2,032. Microsoft reported debt proceeds of zero and repayments of 3,216, with a separate net repayment of 5,746 for debt with maturities of 90 days or less. Those separate lines demonstrate why term-debt observations alone cannot establish complete net borrowing. No automated eligibility conclusion was made for either company. [Apple filing](https://www.sec.gov/Archives/edgar/data/320193/000032019325000079/aapl-20250927.htm) · [Microsoft filing](https://www.sec.gov/Archives/edgar/data/789019/000095017025100235/msft-20250630.htm)

For an independent check, use the filing accession to match SEC observations, confirm their actual dates and units, convert the statement's displayed millions to unscaled USD, then compare each value with the statement and cover page. Verify any additional financing flows against the notes before supplying review evidence. Automated tests use fictional data. The manual checks above establish filing-side expectations and do not validate a live end-to-end normalization run.

## Treasury 10-year yield

`TreasuryYieldService.latest()` reads the 10-year nominal constant-maturity par yield from the [official yearly Treasury XML feed](https://home.treasury.gov/treasury-daily-interest-rate-xml-feed). It selects the newest published observation on or before the current U.S. Eastern date. It checks the previous year only when a valid current-year feed has no usable observation. On weekends and holidays, the service retains the last published observation's date. The result includes tenor, exact percentage points, observation date, retrieval time, and source URL. For example, a fictional value of `4.25` represents 4.25%.

Each backend instance keeps one result for two hours and shares an in-flight refresh across callers. The request uses a ten-second timeout for the full download and a 2 MiB body limit. A failed refresh withholds expired data, sets a minimum 60-second cooldown, and honors a longer `Retry-After`. A failed current-year HTTP or XML request does not trigger a previous-year request. Treasury access requires no SEC User-Agent configuration. The yield is informational and has no effect on valuation availability or cost of equity.

To verify manually, call the Treasury endpoint below. Find its observation date in the official table and compare the **10 Yr** value. Call the endpoint again within two hours and compare the source and retrieval timestamp to check cache reuse. [Official daily rates table](https://home.treasury.gov/resource-center/data-chart-center/interest-rates/TextView?type=daily_treasury_yield_curve)

The live Java check on December 11, 2026 returned **4.88%** for the December 11 observation, matching the **10 Yr** column in Treasury's official CSV. A second call returned the same cached result and retrieval timestamp. [Treasury 2026 daily rates CSV](https://home.treasury.gov/resource-center/data-chart-center/interest-rates/daily-treasury-rates.csv/2026/all?type=daily_treasury_yield_curve&field_tdr_date_value=2026&page&_format=csv)

## Local REST API checks

Start the backend with the Maven command above. In Postman, set the method to **GET**, enter one URL, and choose **Send**. Configure `WORTHMETER_SEC_USER_AGENT` before starting the backend for the three company routes.

| Local URL | Expected response |
| --- | --- |
| `http://localhost:8080/api/v1/health` | `200` with `{"status":"UP"}`, even when provider access is unavailable. |
| `http://localhost:8080/api/v1/companies/search?q=AAPL&limit=5` | `200` with matching identities, including CIK `0000320193` for Apple when present in the directory. |
| `http://localhost:8080/api/v1/companies/AAPL/profile?cik=0000320193` | `200` with Apple identity, available SIC and industry, and `UNVERIFIED` coverage when no trusted evidence provider is configured. |
| `http://localhost:8080/api/v1/companies/AAPL/financials?cik=0000320193` | `200` with supported annual rows and provenance. Compare the row's period, accession, and amounts against the linked filing. `valuationInputs` remains null without verified evidence. |
| `http://localhost:8080/api/v1/market/risk-free-rate` | `200` with the informational `10Y` rate in percentage points, its observation date, and source URL. |

For a validation check, send a search request with `limit=51` and expect `400 INVALID_LIMIT`. The [API contract](../docs/api-specification.md) defines the exact response fields, decimal strings, and failure codes. No production evidence provider or client-facing quota is configured.
