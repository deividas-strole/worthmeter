# AGENTS.md — WorthMeter

These instructions apply to the entire repository.

## Project purpose and constraints

WorthMeter: Stock Fair Value is a free educational stock valuation app, targeting Android first. It estimates intrinsic value using public financial statements and user-adjustable DCF assumptions. It is not a brokerage, stock screener, live quote service, or investment recommendation service.

- Mobile: React Native, Expo, TypeScript; DCF calculations run on the device.
- Backend: Java, Spring Boot, Maven; SEC EDGAR and US Treasury data retrieval, normalization, validation, caching and JSON REST API.
- No database, authentication, monetization, live stock prices, paid market data, or automatic beta estimation in the MVP.
- Keep architecture compatible with future iOS and web clients without building those releases now.

## Read before implementation

Read README.md, docs/architecture.md, docs/requirements.md, docs/valuation-methodology.md, docs/api-specification.md, and docs/roadmap.md. Also read the relevant backend/README.md or mobile/README.md. Proposed financial methods, API contracts and default assumptions are not final until approved. If instructions conflict or a material requirement is unclear, report the issue rather than silently deciding.

## Workflow

1. Inspect the current working tree, existing code and installed tools.
2. For each task, propose a small plan, note dependencies and compatibility issues, and implement only the requested scope after approval where required.
3. Do not install system software, change global settings, add major dependencies, alter the architecture, or change financial methodology without explicit approval.
4. Run relevant tests, lint, type checks and builds when available. Report commands, results, changed files, limitations and any tests not run.
5. Do not commit, push, create branches, open pull requests, deploy or publish without the user's explicit instruction. Never overwrite unrelated local changes. Do not use destructive Git commands.
6. Keep documentation consistent with implemented behavior. Never claim functionality is implemented or verified when it is not.

## Backend standards

- Use clear controller, service, client, DTO, configuration and exception-handling boundaries; separate upstream data parsing from business logic.
- Prefer constructor injection, immutable DTOs, explicit validation and meaningful errors. Use BigDecimal or integral units for financial amounts where appropriate; document precision and rounding.
- Apply a descriptive configurable SEC User-Agent, centralized rate limiting below the published SEC fair-access ceiling, bounded caching, timeouts and bounded retries with backoff. Respect Retry-After and avoid retry storms.
- Preserve source links, CIK, filing accession, reporting dates, units and data-quality flags. Never substitute missing financial inputs with zero.
- Use JUnit and Mockito as appropriate, with local fixtures and mocked upstream requests for deterministic tests. Do not require live SEC or Treasury calls in standard CI.

## Mobile standards

- Use strict TypeScript, functional components, React hooks and clear separation of screens, reusable components, API clients, domain types and pure calculation functions.
- Prefer Expo-compatible libraries. Validate incoming JSON and handle loading, empty, unsupported, stale and error states.
- Keep valuation math independent of React and network requests. Slider changes must recalculate locally.
- Use accessible labels, readable text and non-color indicators; respect Android back navigation.
- Test the calculation engine independently, including boundary conditions, malformed input and precision. Use fictional, clearly labeled fixtures.

## Financial integrity

- Do not implement or change the valuation model until the methodology is approved.
- Distinguish reported CFO minus capex from FCFE and FCFF; match discount rate and debt treatment to the chosen model.
- Do not invent company data, mix currencies or fiscal periods, silently ignore missing facts, or label valuation as an observed stock price.
- Block unsupported or materially unreliable valuations and explain why.
- Display assumptions, data date, source and educational disclaimer. No buy/sell signals or guarantees.

## Security and privacy

Never commit secrets, signing credentials, local environment files, personal data or production credentials. Use environment variables and documented example configuration. Avoid logging raw identifiers or unnecessary user activity. Do not send repository contents to unrelated external services. Keep the public repository free of sensitive information.

## Definition of done

Requested behavior is implemented; relevant checks pass or limitations are disclosed; financial assumptions and source handling are documented; unrelated changes are avoided; user receives a concise reviewable summary. Ask before committing or pushing.
