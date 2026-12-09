# WorthMeter — Valuation methodology

Status: PROPOSED — review and approve before implementation. This is a model specification, not investment advice.

## Objective

Estimate an illustrative intrinsic equity value per common share without market quotes. A DCF value is conditional on the model, input quality and assumptions; it is not an observed price, target price or confidence interval.

## 1. Reported cash flow

For each completed fiscal year:

Reported FCF = operating cash flow (CFO) − capital expenditures (capex)

Use comparable annual periods in USD and normalize capex to a positive cash outflow. Candidate US GAAP concepts: NetCashProvidedByUsedInOperatingActivities, PaymentsToAcquirePropertyPlantAndEquipment. Alternative tags require documented mapping and validation; these concepts are not universally present or sufficient. Do not substitute zero for missing capex or sum overlapping facts. Identify amendments, restatements, duplicates and nonstandard fiscal years; use a coherent set of facts and retain provenance.

Reported FCF is not necessarily FCFE or FCFF. CFO minus capex is a historical display metric, not automatically the correct DCF input.

## 2. Proposed MVP model: equity DCF

An equity DCF avoids needing market capitalization and market-value capital weights for WACC.

Estimated FCFE = CFO − capex + net borrowing

Net borrowing = debt proceeds − principal repayments, measured over the same fiscal period.

This is an approximation for compatible US GAAP reporters; verify financing classifications, leasing, noncontrolling interests, preferred equity and other claims as relevant. If components are unavailable or the capital structure cannot be handled reliably, withhold valuation. Historical FCFE may be noisy because of financing activity. The normalization policy and any use of CFO minus capex as a proxy under an explicit zero-net-borrowing assumption require owner approval and disclosure. Do not silently adopt that proxy.

Discount FCFE using the cost of equity (r). Do not mechanically add cash or subtract debt from an FCFE present value; those adjustments belong to a consistent enterprise-to-equity bridge or a separately justified non-operating-asset adjustment. MVP should not double-count debt or cash.

## 3. Calculation

Inputs:
- F0: approved normalized annual FCFE base in USD.
- g: annual forecast cash-flow growth, expressed as a decimal.
- r: cost of equity as a decimal.
- gt: perpetual terminal growth as a decimal.
- N: number of forecast years (proposed default 5).
- S: eligible current common shares outstanding on a consistent basis.

For t = 1 through N:
- F(t) = F0 × (1 + g)^t
- PV(t) = F(t) / (1 + r)^t

Terminal value at year N:
- TV = F(N) × (1 + gt) / (r − gt)

Estimated equity value:
- E = sum of PV(t) + TV / (1 + r)^N

Estimated value per share = E / S.

Use full internal precision and round only for display. Rates in API/calculation code must explicitly distinguish decimals from percentage-point UI labels.

## 4. Discount rate and scenarios

The US Treasury 10-year yield is a risk-free reference, not the full cost of equity. CAPM for education: cost of equity = risk-free rate + beta × equity risk premium. Company-specific beta requires market return data and is not automatically calculated in v1. Use a user-adjustable cost of equity.

Candidate illustrative assumptions for review: 5 years, 10% cost of equity, 2.5% terminal growth, and a documented, bounded growth default or manual entry. These are not universal or company-specific recommendations. Do not extrapolate historical CAGR from zero or negative endpoints; flag extreme, unstable or unsupported growth.

Bear/base/bull are independent assumption scenarios; they are not probabilities. Proposed bear uses lower growth and higher discount rate; bull uses higher growth and lower discount rate. Scenario offsets, bounds and ordering rules require approval. Calculate each scenario separately and validate each one. Do not manufacture a range if scenarios are invalid or out of order.

## 5. Alternative: FCFF (future, not MVP)

A consistent enterprise DCF may use after-tax operating profit plus depreciation/amortization minus capex minus change in operating working capital, discounted at WACC. An enterprise-to-common-equity bridge then accounts for appropriate cash/nonoperating assets, debt, preferred equity and other claims before dividing by compatible common shares. This model is not interchangeable with the proposed equity DCF and must be separately approved.

## 6. Eligibility and validation

Reject nonfinite inputs, missing critical facts, nonpositive share count, invalid forecast horizon, r <= gt, r <= 0, g <= -1 or gt <= -1. Require a positive supported base for the simple perpetual-growth MVP; explain when negative/unstable cash flows require an alternative model. Do not mix currencies, consolidated/subsidiary facts or periods. Use point-in-time common shares with date and class basis; do not substitute weighted-average diluted EPS shares without a separately approved policy. Verify share splits, dilution risk, multiple share classes and preferred interests; withhold where unsupported. Document staleness and any assumptions.

## 7. Sources and reproducibility

- SEC EDGAR Company Facts: https://data.sec.gov/api/xbrl/companyfacts/
- SEC API guide: https://www.sec.gov/search-filings/edgar-application-programming-interfaces
- US Treasury rates: https://home.treasury.gov/resource-center/data-chart-center/interest-rates

Show the reporting period, filing date, data source, selected base cash flow, shares date, assumptions and method version. A valuation should be reproducible from these inputs.

## 8. Test cases before release

Use fictional inputs and independently calculated expected values. Test zero growth, positive growth, discount-rate sensitivity, terminal growth sensitivity, invalid denominator, missing data, negative base, zero shares, unit conversion, very large amounts, scenario ordering and percentage-to-decimal conversion. Reconcile real sample companies against their published financial statements before declaring data parsing reliable.

## Approval gate

The FCFE model, base normalization, share handling, assumptions, scenario offsets, fiscal-year selection and eligibility rules are proposed, not approved. Do not implement production valuation until these decisions are reviewed.
