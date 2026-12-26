# How WorthMeter estimates the value of a share

**Which calculation am I seeing?** The current backend uses [discounted cash flow](#how-the-current-backend-works). The plan for the first release uses the earnings-based calculation below. The examples on this page illustrate the planned meter.

## How to read the planned meter?

> **WorthMeter Value** estimates what one share could be worth based on the company’s earnings over the last 12 months and how quickly earnings per share have grown. We limit the growth rate to 7.5% because past growth may slow.

The market price plays no part in the calculation. The estimate cannot tell you where the stock price will go.

### Why does Apple show two growth rates?

Using [Apple’s FY2023 filing](https://www.sec.gov/Archives/edgar/data/320193/000032019323000106/aapl-20230930.htm) and [FY2026 filing](https://www.sec.gov/Archives/edgar/data/320193/000032019326000026/aapl-20260926.htm), the planned meter would show the following result as of the FY2026 report.

| Apple (AAPL) | Result |
| --- | ---: |
| **WorthMeter Value** | **$211.03 per share** |
| Earnings per share over the last 12 months | $8.98 |
| Historical annual earnings growth, FY2021–FY2026 | 9.87% |
| Growth used in the estimate | 7.5% |

Apple earned $5.61 per share in 2021 and $8.98 in 2026. Growing at a steady 9.87% per year would take earnings from the first amount to the second in five years. Actual growth varied from year to year.

We use Benjamin Graham’s formula with a limit on growth.

**Estimated value per share = earnings per share × (8.5 + 2 × growth)**

We enter 7.5% as 7.5. For Apple, that gives **$8.98 × (8.5 + 2 × 7.5) = $211.03**.

### How we choose the numbers

- **Earnings per share (EPS)** shows how much profit the company reported for each common share. We use diluted EPS, which takes into account potential additional shares. We use the latest 12 months of earnings reported to the SEC and account for stock splits.
- **Historical growth** measures how quickly annual EPS changed over five completed fiscal years. We use three years when the longer comparison is unavailable and show which period we used.
- **Growth used in the estimate** follows the historical rate between 0% and 7.5%. If earnings grew 4%, we use 4%. If they grew 12%, we use 7.5%. If they fell between two profitable years, we use 0%. That assumes earnings stabilize and can overstate value if they keep falling.

Graham’s formula calls for expected future growth. We use past growth as an estimate. WorthMeter chose the limits, so two companies growing faster than 7.5% receive the same multiplier of 23.5 times earnings.

### Why a warning or no value?

| What the meter shows | What it means |
| --- | --- |
| An estimate | The figures passed the checks. A temporary jump in profits can still make the estimate too high. |
| An estimate with a warning | Annual growth exceeded 20% or the company had a loss during the period. For example, Amazon’s 2020–2025 annual growth was 27.96%, yet it lost money in 2022. |
| Valuation unavailable | Earnings over the latest 12 months were zero or negative, or we could not verify a usable earnings history. For example, AT&T reported losses in both potential starting years for its 2025 estimate. |

An unavailable estimate never means a share is worth zero. [See the filings and worked examples](METHODOLOGY.md#worked-examples-using-sec-filings).

## How the current backend works

The existing discounted cash flow (DCF) calculation asks how much the cash a business may generate in the future is worth today.

1. Subtract spending on property, plant and equipment from operating cash flow. Average the last three years of this **free cash flow**.
2. Use three to ten consecutive years of positive free cash flow to estimate growth. Limit that rate to −10% through +10% and project cash flow for five years.
3. Convert those amounts into today’s dollars using a 10% annual discount rate. Include the value of cash flows after year five, assuming 2.5% annual growth from then on.
4. Divide the total by verified outstanding common shares, including economically equivalent classes even when they do not trade publicly.

A profitable company can spend heavily on new facilities and have negative free cash flow. The current model can withhold an estimate in that situation. It also excludes banks and insurers. The [current DCF methodology](METHODOLOGY.md#current-discounted-cash-flow-model) explains the assumptions and checks.

<details>
<summary>See Apple’s cash flow calculation under the current model</summary>

The figures come from [Apple’s fiscal 2026 annual report](https://www.sec.gov/Archives/edgar/data/320193/000032019326000026/aapl-20260926.htm). The first two amounts in each row come from the cash flow statement. We calculate the last one. All amounts are in millions of US dollars.

| Fiscal year | Operating cash flow | Capital spending | Free cash flow we calculate |
| --- | ---: | ---: | ---: |
| 2026 | 145,097 | 9,041 | 136,056 |
| 2025 | 111,482 | 12,715 | 98,767 |
| 2024 | 118,254 | 9,447 | 108,807 |

We average the latest three years to reduce the influence of any one year. For Apple, that's **$114.54 billion** in annual free cash flow for the whole business. This is the starting point for the forecast.

The calculation is sensitive to the discount rate. For a company with flat cash flow for five years followed by 2.5% annual growth, about **69% of the estimate** comes from cash flows beyond year five at a 10% discount rate. Raising the discount rate to 11% would lower the total estimate by about **12%**, even with the same cash flows.

</details>

WorthMeter is an educational tool. A difference between the estimate and market price alone is no reason to buy or sell.
