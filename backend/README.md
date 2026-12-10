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

The starter listens on port 8080. A request to `/` returns HTTP 404 until routes are added. The context test starts Spring without contacting upstream services. On macOS or Linux, use `bash ./mvnw` with the same goals.

## SEC ticker directory

Set `WORTHMETER_SEC_USER_AGENT` to your application or organization name followed by a real contact email before using the directory service. The service refuses to send an SEC request without that setting.

`SecTickerDirectory` reads the [SEC ticker mapping](https://www.sec.gov/files/company_tickers.json). It uppercases symbols while preserving punctuation and formats CIKs as ten-digit strings. Search prioritizes exact ticker matches, then ticker prefixes, company name prefixes, and company name substrings. Exact lookup returns all matches when a symbol is ambiguous. Directory matches indicate a listing in the SEC file.

The backend caches one validated directory of at most 50,000 rows for 24 hours per instance. Concurrent callers share a refresh. Expired data is withheld if refresh fails, and another refresh can be attempted after a 30-second cooldown, subject to SEC `Retry-After`. The shared client spaces requests at 200 ms, uses a five-second connection timeout and ten-second request timeout, and makes at most three attempts for transient failures. Deployments with multiple instances must coordinate their aggregate limit per [SEC fair-access guidance](https://www.sec.gov/about/developer-resources).

The service is internal. The mobile-facing search endpoint is part of Milestone 3.

## SEC submissions and Company Facts

`SecCompanyDataService` takes a ten-digit CIK from the ticker directory and fetches [EDGAR Submissions and Company Facts](https://www.sec.gov/search-filings/edgar-application-programming-interfaces). Each result carries the company name, source URL, retrieval timestamp, and the original JSON. This preserves SEC filing accessions, filing and reporting dates, units, and fact values for later processing. Submissions includes recent filings and the SEC's references to older files.

Both feeds share the ticker directory's SEC HTTP client and request protections. They share one least-recently-used cache capped at 32 entries and 16 million JSON characters per backend instance. Successful results expire after 24 hours. Failed lookups have a 30-second cooldown, subject to SEC `Retry-After`, and expired data is withheld. These clients are internal.

`SecFactExtractor` reads observations for caller-specified taxonomy and concept pairs from a Company Facts document, such as US GAAP operating cash flow or DEI common shares outstanding. It retains separate observations for each reported unit, period and filing, including amendments. Amounts use `BigDecimal` and a missing amount remains null. An absent concept yields no observations. Filing accessions and dates, source URL, CIK and retrieval time travel with the observation. Annual selection, reported free cash flow derivation and share eligibility are pending methodology review.
