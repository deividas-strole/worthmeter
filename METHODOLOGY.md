# WorthMeter Valuation Methodology

## 1. Purpose

WorthMeter estimates intrinsic value per share using
discounted cash flow (DCF) analysis and financial data
obtained from official SEC filings.

## 2. Valuation Model

The MVP uses a simplified equity cash flow model
approximating Free Cash Flow to Equity (FCFE).

Free Cash Flow = Operating Cash Flow - Capital Expenditures

The model assumes zero future net borrowing.

Cash and debt balances are collected separately but
are not directly added to or subtracted from the
estimated equity value.

## 3. Historical Data

Retrieve up to 10 years of annual free cash flow data.

Use the three most recent consecutive annual free
cash flow values to calculate the starting cash flow.

Starting Cash Flow = Average of the last 3 annual FCF values

## 4. Growth Rate

Calculate the historical compound annual growth rate
(CAGR) using the oldest and newest usable consecutive
annual free cash flow observations.

CAGR = (Ending FCF / Beginning FCF)^(1 / Years) - 1

Use the number of annual intervals, not the number
of observations, for Years.

Limit the projected growth rate to a range between
-10% and +10%.

## 5. Forecast Period

Project free cash flow for five years.

FCF(t) = Starting FCF * (1 + Growth Rate)^t

## 6. Discount Rate

Use a default annual discount rate of 10%.

Present Value(t) = FCF(t) / (1 + Discount Rate)^t

## 7. Terminal Value

Use a default perpetual growth rate of 2.5%.

Terminal Value =
FCF(5) * (1 + Terminal Growth Rate)
/ (Discount Rate - Terminal Growth Rate)

Discount the terminal value to present value.

The discount rate must exceed the terminal growth rate.

## 8. Estimated Equity Value

Estimated Equity Value =
Sum of discounted projected free cash flows
+ Discounted Terminal Value

## 9. Estimated Intrinsic Value Per Share

Intrinsic Value Per Share =
Estimated Equity Value / Shares Outstanding

## 10. Data Validation

Do not calculate a valuation when required data
is missing, unreliable, or unsuitable for the model.

Require at least three consecutive annual FCF values
and positive cash flows throughout the selected history.

Shares outstanding must be greater than zero.

Never replace missing reported financial data with
fictional values.

### How the meter explains a result

The validation API returns a status, a compatibility flag named `valid`,
and a user-facing `reason`. Use the status to render the meter.

- `VALID` (`valid: true`): the inputs passed the checks. Show the estimate
  when calculated. The reason is null.
- `WARNING` (`valid: true`): show the estimate with its reason visible
  directly below it. For GOOG and GOOGL, if preferred stock is detected
  on the filing cover, the simplified estimate excludes preferred dividends
  and possible dilution at conversion. This can overstate common share value.
  All other checks must pass. No other issuer receives this exception.
- `UNSUPPORTED` (`valid: false`): clear any prior estimate, hide the needle
  and show “Valuation unavailable” with the reason. Never display $0 as
  a substitute. A failed check takes priority over any warning.

The preferred-stock check currently covers only the reviewed filing paths.
A missing flag does not prove there are no other claims on equity.

## 11. Default Assumptions

- Historical period: Up to 10 years
- Starting cash flow: 3-year average
- Forecast period: 5 years
- Minimum projected growth: -10%
- Maximum projected growth: +10%
- Discount rate: 10%
- Terminal growth rate: 2.5%

## 12. Limitations

The model provides an estimate, not a precise
determination of company value.

The discount rate and terminal growth rate are
model assumptions, not observed financial data.

The simplified equity cash flow model assumes
zero future net borrowing and does not fully
account for all financing and reinvestment needs.

Banks, insurance companies, and other businesses
unsuitable for this model are excluded.

## 13. Data Source

SEC EDGAR Company Facts API:

https://data.sec.gov/api/xbrl/companyfacts/

## 14. Disclaimer

WorthMeter is an educational financial analysis tool.
Its estimates are not investment recommendations.