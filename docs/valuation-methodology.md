# WorthMeter — Valuation methodology

Status: Approved MVP methodology under issue #10 on December 11, 2026. Implementation and verification are tracked separately.

## Objective

Estimate an illustrative intrinsic equity value per common share without market quotes. A DCF value is conditional on the model, input quality and assumptions; it is not an observed price, target price or confidence interval.

## 1. Reported cash flow

For each completed fiscal year:

Reported FCF = operating cash flow (CFO) − capital expenditures (capex)

Use consolidated USD US GAAP observations supported by domestic annual filings. Match cash flow inputs on actual fiscal start and end dates and require a coherent same-accession set of required facts. SEC fiscal labels provide context alongside the dates and filing evidence. Accept verified regular 52- and 53-week fiscal years. Exclude transition and partial-year periods from the valuation base.

Collapse identical observations for selection and retain their provenance. Prefer a later filing when it supplies a coherent, complete restated set for the same period. If a later filing changes a required amount and provides only a partial restatement, flag the conflict and withhold that period from valuation until reconciled.

Start with `us-gaap:NetCashProvidedByUsedInOperatingActivities` for CFO and `us-gaap:PaymentsToAcquirePropertyPlantAndEquipment` for capex. Apply a documented sign rule for each concept so capex is a positive outflow. Additional concepts require documented mapping and filing validation. Compute reported FCF only when both amounts are supported for the same period. Keep independently valid metrics and show gaps in up to ten years of history, targeting at least five when available. A missing amount stays missing.

Reported FCF is not necessarily FCFE or FCFF. CFO minus capex is a historical display metric, not automatically the correct DCF input.

## 2. Approved MVP model: equity DCF

An equity DCF avoids needing market capitalization and market-value capital weights for WACC.

Estimated FCFE = CFO − capex + net borrowing

Net borrowing = debt proceeds − principal repayments, measured over the same fiscal period.

Use verified debt proceeds and principal repayments for the same period. Reconcile financing classifications and overlapping aggregate and component tags, including lease-related flows where relevant. Preserve available cash and debt balances with their concept and as-of dates for context. A balance-sheet change in debt does not establish net borrowing. Use zero for a debt flow only when supported by filing evidence. Withhold FCFE for incomplete financing data. The MVP excludes a zero-net-borrowing proxy.

Use the median FCFE of the latest three consecutive, complete annual periods as the valuation base. Require positive reported FCF and positive estimated FCFE in each of the three years. Withhold automatic valuation if the largest FCFE exceeds three times the smallest, or if absolute net borrowing exceeds 20% of reported FCF in any of those years. For example, fictional annual FCFE of $75M, $82M, and $90M yields an $82M base if the periods also meet the other eligibility checks.

Discount FCFE using the nominal USD cost of equity (r). The MVP estimates common equity directly and omits a separate balance-sheet cash or debt adjustment.

## 3. Calculation

Inputs:
- F0: approved normalized annual FCFE base in USD.
- g: annual forecast cash-flow growth, expressed as a decimal.
- r: cost of equity as a decimal.
- gt: perpetual terminal growth as a decimal.
- N: five explicit forecast years.
- S: eligible current common shares outstanding on a consistent basis.

For t = 1 through N:
- F(t) = F0 × (1 + g)^t
- PV(t) = F(t) / (1 + r)^t

Terminal value at year N:
- TV = F(N) × (1 + gt) / (r − gt)

Estimated equity value:
- E = sum of PV(t) + TV / (1 + r)^N

Estimated value per share = E / S.

Use annual end-of-year discounting, with the first forecast cash flow one year from the model's valuation date. Keep full internal calculation precision and round USD per-share estimates to cents for display. Keep decimal calculation rates distinct from percentage-point UI labels. API numeric serialization remains a separate contract decision.

## 4. Discount rate and scenarios

Use a user-adjustable nominal USD cost of equity. Display the latest available official US Treasury 10-year constant-maturity par yield as an informational risk-free reference, with its source and actual observation date. Use the latest published observation on weekends and holidays. An unavailable yield does not block an otherwise eligible valuation. CAPM may be explained for education using risk-free rate + beta × equity risk premium. The MVP omits automatic beta estimation and automatic discount-rate derivation from the Treasury yield.

Illustrative base defaults are 3% annual forecast growth, 10% cost of equity, and 2.5% terminal growth. Forecast growth applies in years one through five. Terminal growth applies from year six onward. Historical growth may be shown for context when meaningful and does not automatically set the forecast. Avoid computing historical CAGR from zero or negative endpoints.

Generate the initial bear scenario with forecast growth two percentage points below the base and cost of equity two points above it. Reverse those offsets for bull. Keep the initial terminal growth the same across all three. Calculate and validate each scenario independently. Display its assumptions and estimate without implying a probability. Explain invalid inputs or out-of-order estimates and withhold the ordered range until corrected. Do not silently clip inputs.

| Scenario | Forecast growth | Cost of equity | Terminal growth | Fictional value per share |
| --- | ---: | ---: | ---: | ---: |
| Bear | 1% | 12% | 2.5% | $83.15 |
| Base | 3% | 10% | 2.5% | $114.47 |
| Bull | 5% | 8% | 2.5% | $170.45 |

The example uses the five-year horizon, an $82M FCFE base, and 10M eligible common shares.

## 5. Alternative: FCFF (future, not MVP)

A consistent enterprise DCF may use after-tax operating profit plus depreciation/amortization minus capex minus change in operating working capital, discounted at WACC. An enterprise-to-common-equity bridge then accounts for appropriate cash/nonoperating assets, debt, preferred equity and other claims before dividing by compatible common shares. This model is not interchangeable with the proposed equity DCF and must be separately approved.

## 6. Eligibility and validation

Reject nonfinite inputs, missing critical facts, a nonpositive share count or FCFE base, and a forecast horizon other than five years. Each scenario must use forecast growth between −10% and 15%, cost of equity between 6% and 25%, and terminal growth between 0% and 3%, inclusive. Require cost of equity to exceed terminal growth by at least two percentage points.

Use the latest verified positive point-in-time common shares outstanding as of the valuation date, on the same basis as the listing. Preserve the shares unit, as-of date, filing source, and class basis. Start with a disclosure such as `dei:EntityCommonStockSharesOutstanding` and verify it against the filing and share structure. Require a share observation no more than 180 days old. Withhold valuation after a known split or material share change until the count is verified on the new basis. Weighted-average basic and diluted EPS shares are outside the approved share policy.

Support US-listed, non-financial operating companies with consolidated USD US GAAP reporting, one supported common share class, and comparable annual data. Exclude banks, insurers, REITs, funds, ADRs, multi-class structures, and issuers whose preferred interests, noncontrolling interests, or other claims make the common-equity result unreliable. Ineligible issuers may remain searchable and show independently verified historical facts.

## 7. Sources and reproducibility

- SEC EDGAR Company Facts: https://data.sec.gov/api/xbrl/companyfacts/
- SEC API guide: https://www.sec.gov/search-filings/edgar-application-programming-interfaces
- US Treasury rates: https://home.treasury.gov/resource-center/data-chart-center/interest-rates

Preserve each fact's CIK, concept, unit, reporting dates, filing form, accession, filing date, source URL, and retrieval time where available. Use Submissions for filing context and Company Facts for observations. Show the selected periods, filing sources, base cash flow, share count and date, valuation date, scenario assumptions, method version, and material warnings. A valuation should be reproducible from these inputs.

## 8. Test cases before release

Use fictional inputs and independently calculated expected values. Test zero and positive growth, discount-rate and terminal-growth sensitivity, invalid rates and spread, missing data versus reported zero, negative base, zero and stale shares, unit conversion, very large amounts, scenario ordering, and percentage-to-decimal conversion. Test annual period matching with mixed currencies, regular 52- and 53-week years, transition periods, duplicates, and complete and partial restatements. Reconcile representative real observations against the official cash-flow statements, filing cover pages, and relevant debt notes.

## Implementation gates

Issue #10 records the approved financial methodology. SEC concept mapping, annual selection, and financial reconciliation belong to issue #6. The on-device DCF engine and API contract are separate work. Each implementation follows the approval checkpoints in AGENTS.md.
