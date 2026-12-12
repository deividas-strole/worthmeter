# WorthMeter Mobile

React Native, Expo and TypeScript application, targeting Android first.

Planned features:
- Company ticker search.
- Historical free cash flow chart.
- Bear, base and bull DCF valuation estimates.
- Interactive growth, discount and terminal growth assumptions.
- Methodology, sources and educational disclaimer.

The on-device DCF engine lives in [src/valuation](src/valuation). The project uses Expo SDK 58, strict TypeScript, Node.js 24 and npm 11.

## Local setup

From this directory:

```powershell
npm ci
npm test
npm run typecheck
npm run export:android
npm start
```

Scan the QR code with a compatible Expo Go installation on Android. If an Android emulator is configured and available, press `a` in the Expo terminal. The export command checks the JavaScript bundle. A local native build requires the Android SDK platform and build tools for the selected Expo SDK.

## Valuation engine

`readValuationInputs` accepts the valuation fields from an API financials response, preserves the backend's ineligibility reasons, and validates the eligible input shape. Calculations consume the validated inputs and assumption strings in percentage points. For example, `"2.5"` becomes `0.025` for calculation. Treasury rates are informational.

The engine uses 40 significant digits of decimal arithmetic, with no intermediate cent rounding. Calculation results are plain decimal strings. The display value uses half-up rounding to two decimal places. The range uses calculation-precision values for ordering. Invalid assumptions or reversed estimates suppress the range while preserving any valid estimates.

The tests use fictional eligible inputs and independently calculated expected results. To reproduce the base case in a spreadsheet, enter $82 million as initial FCFE and 10 million as shares. Grow the cash flow by 3% each year for five years and discount each at 10%. Divide year-five FCFE times 1.025 by 0.075 to calculate terminal value. Discount it for five years at 10%, add the annual present values, and divide by shares. The result rounds to $114.47 per share.

The engine needs an eligible FCFE base and a verified, current common share count from the backend. Missing or incompatible inputs cannot produce a valuation. The app screens do not yet call the engine, so the Android export checks the current app bundle. The standalone tests exercise the engine directly.
