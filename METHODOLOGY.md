# WorthMeter valuation methodology

**Current API.** The [valuation endpoint](backend/src/main/java/com/lakeapps/worthmeter/controller/CompanyController.java) uses [discounted cash flow](#current-discounted-cash-flow-model). The Java implementation remains in place during the transition.

**Planned first release.** The Graham calculation below is the specification for the next model. The examples show what that model would return. See [How WorthMeter works](HOW_IT_WORKS.md) for the explanation shown to users.

## Planned Graham estimate

In chapter 11 of *The Intelligent Investor*, Benjamin Graham illustrates a formula using normal earnings and **expected** annual growth over the next seven to ten years. WorthMeter uses trailing diluted earnings per share (EPS) and historical growth as proxies. The historical window, fallback, growth limits and warnings are WorthMeter choices. They can materially change the result.

```text
historical growth (%) = 100 × ((ending annual EPS / starting annual EPS)^(1 / years) − 1)
g                     = min(7.5, max(0, historical growth in percentage points))
value per share (USD) = trailing diluted EPS × (8.5 + 2 × g)
```

Enter 7.5% as `7.5` in this formula. The multiplier ranges from 8.5 to 23.5. EPS already measures earnings per share, so there is no further division by shares outstanding. Market price, bond yields and free cash flow do not enter this calculation.

Keep full precision through the history check, growth limits, warning thresholds and multiplication. Round the final USD estimate to cents, half up. Round displayed rates separately. Never feed a displayed rate back into the calculation.

### 1. Identify comparable earnings

Use filings available on the calculation date. Start with [SEC EDGAR Company Facts](https://www.sec.gov/search-filings/edgar-application-programming-interfaces) and verify the consolidated diluted earnings per common share in the company's annual and interim statements. For US GAAP, look for `us-gaap:EarningsPerShareDiluted` in `USD/shares`. Keep the fiscal dates, filing date and accession number with each input.

- Match the same issuer, economic share class, currency and reporting basis throughout. Exclude segment figures, basic EPS and adjusted earnings.
- Match facts by the period they cover. A later filing may repeat an earlier year. Count that year once and prefer a verified restatement. If conflicting amounts cannot be reconciled, withhold the estimate.
- Put every figure on the same split-adjusted basis. For a two-for-one split, divide pre-split EPS by two only if the filing has not already done so. Use the restated comparative figure when available. Withhold the estimate if the split basis is uncertain.

### 2. Assemble trailing twelve-month EPS

Use the latest reported fiscal year when it is the most recent period. When a newer interim report is available, use matching year-to-date periods from consecutive fiscal years.

```text
trailing EPS ≈ last full fiscal year EPS − prior year-to-date EPS + current year-to-date EPS
```

For a nine-month report, remove the first nine months of the prior year before adding the first nine months of the current year. This leaves the prior fourth quarter and the current first three quarters. Never add overlapping quarters to a full year.

The interim calculation is approximate because diluted share counts and reported EPS rounding can differ across periods. If the periods cannot be matched or the required inputs are missing, return `UNSUPPORTED`. Trailing EPS must be positive.

### 3. Select the growth period

Anchor the growth calculation to the latest **completed fiscal year**, even when trailing EPS includes a newer quarter.

1. Try six consecutive annual EPS figures spanning **five** growth intervals. Require comparable data for each year and positive EPS at both endpoints.
2. If that window is unavailable, try four consecutive annual figures spanning **three** intervals, ending in the same year. This includes cases where only the older starting EPS was zero or negative. Identify the shorter period and why it was used.
3. If neither window qualifies, return `UNSUPPORTED` with the reason. Do not skip a missing year, move the ending year back or substitute 0% for undefined growth.

A loss **inside** a complete window with positive endpoints triggers a warning. It does not invalidate the endpoints or justify switching to a shorter period.

### 4. Apply the growth limits

Show the fiscal years used, historical growth and applied growth separately. Evaluate the following rules on the unrounded historical rate.

| Historical annual EPS growth | Applied growth | Explanation for the meter |
| --- | ---: | --- |
| Below 0%, with positive endpoints | 0% | Earnings declined. We assume they stabilize, which may overstate value if the decline continues. |
| 0% through 7.5% | Historical rate | The estimate uses the observed annual growth rate. |
| Above 7.5% through 20% | 7.5% | We limit growth because the past pace may slow. |
| Above 20% | 7.5% | Warn that unusually high growth may be temporary or reflect a low starting point. |

### 5. Explain the result

- **`VALID`** — Show the estimate and both growth rates. Explain any cap or floor even when no warning applies.
- **`WARNING`** — Show the estimate and all applicable reasons. Warn when historical growth exceeds 20% or an intervening year had a loss. The cap alone does not trigger this status.
- **`UNSUPPORTED`** — Clear any previous value, hide the needle and show “Valuation unavailable” with the specific reason. This takes priority over warnings. Never show $0 in place of missing data.

### Worked examples using SEC filings

#### Apple (AAPL) — capped growth

As of the [FY2026 annual filing](https://www.sec.gov/Archives/edgar/data/320193/000032019326000026/aapl-20260926.htm), trailing EPS equals FY2026 diluted EPS. The [FY2023 filing](https://www.sec.gov/Archives/edgar/data/320193/000032019323000106/aapl-20230930.htm) supplies the earlier comparative figures.

| Fiscal year | 2021 | 2022 | 2023 | 2024 | 2025 | 2026 |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Diluted EPS | $5.61 | $6.11 | $6.13 | $6.08 | $7.46 | $8.98 |

- Historical growth over five intervals = `100 × ((8.98 / 5.61)^(1/5) − 1)` ≈ **9.87%**.
- Applied growth = **7.5%**. The multiplier is `8.5 + 2 × 7.5 = 23.5`.
- Estimated value per share = **$8.98 × 23.5 = $211.03**.

#### Amazon (AMZN) — warning

At the [FY2025 filing](https://www.sec.gov/Archives/edgar/data/1018724/000101872426000004/amzn-20251231.htm), diluted EPS had risen from [$2.09 in FY2020](https://www.sec.gov/Archives/edgar/data/1018724/000101872423000004/amzn-20221231.htm) to $7.17. Amazon lost $0.27 per share in FY2022.

Historical growth was **27.96%** and applied growth was **7.5%**. At that filing date, `7.17 × 23.5 = 168.495` rounds to **$168.50** per share. Explain both reasons for the warning.

> Earnings grew unusually quickly and Amazon reported a loss in 2022. The five-year growth rate hides that loss. We used 7.5% growth.

#### AT&T (T) — unavailable

At the [FY2025 filing](https://www.sec.gov/Archives/edgar/data/732717/000073271726000120/t-20251231.htm), annual EPS was $3.04 per share. The [FY2022 filing](https://www.sec.gov/Archives/edgar/data/732717/000073271723000011/t-20221231.htm) shows losses per share of $0.75 in FY2020 and $1.13 in FY2022. Neither growth rate is defined for this model.

> Valuation unavailable. AT&T reported losses in both years we could use to start the growth calculation.

### Limitations

One-time gains, losses and share buybacks can change EPS without a comparable change in recurring business earnings. A high starting or ending year can distort growth. The cap gives every company above 7.5% the same earnings multiplier. The formula does not separately price debt, cash balances, business risk or reinvestment needs. The result is an educational estimate and carries no buy or sell recommendation.

---

## Current discounted cash flow model

`GET /api/companies/valuation` still calls [DcfCalculator](backend/src/main/java/com/lakeapps/worthmeter/service/DcfCalculator.java). Its growth input is **free cash flow (FCF)**. The 7.5% EPS growth cap applies only to the planned Graham model.

### Inputs and calculation

The backend approximates free cash flow to equity using operating cash flow less capital spending on property, plant and equipment. It assumes zero net borrowing. Cash and debt are collected separately and do not directly adjust equity value.

Use three to ten consecutive annual observations of positive FCF and a verified positive common share count. Average the latest three FCF values for the starting amount. Calculate annual growth from the oldest and newest values over the number of intervals between them, then limit it to −10% through +10%.

```text
growth = (newest FCF / oldest FCF)^(1 / (number of observations − 1)) − 1
projected FCF(t) = starting FCF × (1 + limited growth)^t, for years 1 through 5
present value(t) = projected FCF(t) / (1 + 0.10)^t
terminal value = projected FCF(5) × (1 + 0.025) / (0.10 − 0.025)
equity value = sum of present values for years 1–5 + terminal value / (1 + 0.10)^5
value per share = equity value / shares outstanding
```

The 10% discount rate must exceed the 2.5% perpetual growth rate. Both are assumptions. Borrowing, reinvestment needs and risk vary by business. The current model excludes banks, insurers and other businesses unsuited to this approach.

### Current validation and meter behavior

The validation API returns a status, a compatibility flag named `valid`,
and a user-facing `reason`. Use the status to render the meter.

- `VALID` (`valid: true`) — the inputs passed the checks. Show the estimate
  when calculated. The reason is null.
- `WARNING` (`valid: true`) — show the estimate with its reason visible
  directly below it. For GOOG and GOOGL, if preferred stock is detected
  on the filing cover, the simplified estimate excludes preferred dividends
  and possible dilution at conversion. This can overstate common share value.
  All other checks must pass. No other issuer receives this exception.
- `UNSUPPORTED` (`valid: false`) — clear any prior estimate, hide the needle
  and show “Valuation unavailable” with the reason. Never display $0 as
  a substitute. A failed check takes priority over any warning.

The preferred-stock check currently covers only the reviewed filing paths.
A missing flag does not prove there are no other claims on equity.
