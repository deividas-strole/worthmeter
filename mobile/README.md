# WorthMeter Mobile

React Native, Expo and TypeScript application, targeting Android first.

Planned features:
- Company ticker search.
- Historical free cash flow chart.
- Bear, base and bull DCF valuation estimates.
- Interactive growth, discount and terminal growth assumptions.
- Methodology, sources and educational disclaimer.

DCF calculations will run on the device in a testable TypeScript module. The starter uses Expo SDK 58, strict TypeScript, Node.js 24 and npm 11.

## Local setup

From this directory:

```powershell
npm ci
npm run typecheck
npm run export:android
npm start
```

Scan the QR code with a compatible Expo Go installation on Android. If an Android emulator is configured and available, press `a` in the Expo terminal. The export command checks the JavaScript bundle. A local native build requires the Android SDK platform and build tools for the selected Expo SDK.
