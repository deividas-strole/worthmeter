# WorthMeter — Development roadmap

Status: initial plan. Complete and review each milestone before moving to dependent work. No dates or release promises are assumed.

## Milestone 0 — Repository and planning
- [x] Create GitHub monorepo and shared .gitignore.
- [x] Add root README and architecture notes.
- [x] Add Codex instructions, requirements, proposed methodology, API contract and roadmap.
- [ ] Review and approve MVP scope and financial methodology.

## Milestone 1 — Local project initialization
- [ ] Clone or pull the repository into a single local folder.
- [ ] Open the same folder in IntelliJ IDEA and Codex Desktop (Local mode).
- [x] Check Java, Maven, Node.js, npm, Git and Expo requirements.
- [x] Select compatible supported versions and record them.
- [x] Initialize Spring Boot in backend/ and Expo TypeScript in mobile/ without overwriting documentation.
- [x] Verify backend and mobile starter builds; test on Android with Expo Go.
- [x] Configure reproducible wrappers/lockfiles and basic CI.

## Milestone 2 — SEC and Treasury integration
- [ ] Implement SEC ticker directory and company profile lookup.
- [ ] Configure SEC User-Agent, rate limiting, caching, timeouts and backoff.
- [ ] Implement Company Facts retrieval and annual fact selection.
- [ ] Normalize CFO, capex, borrowing, shares and any approved other inputs.
- [ ] Preserve provenance; validate missing data, amendments, units and fiscal periods.
- [ ] Implement Treasury yield retrieval.
- [ ] Verify representative real filings manually and test with deterministic fixtures.

## Milestone 3 — Backend REST API
- [ ] Review and freeze initial API contract.
- [ ] Implement search, profile, financials, Treasury and health endpoints.
- [ ] Implement error handling, cache and eligibility states.
- [ ] Add unit/integration and contract tests.

## Milestone 4 — Valuation engine
- [ ] Approve DCF model, base normalization, assumptions, scenarios and share policy.
- [ ] Implement pure TypeScript calculations.
- [ ] Validate results against independent numerical examples.
- [ ] Test all boundaries, invalid assumptions and sensitivity behavior.

## Milestone 5 — Mobile UI
- [ ] Company search and detail views.
- [ ] Historical free cash flow chart.
- [ ] Bear/base/bull cards and interactive assumptions.
- [ ] Loading/error/unsupported states, source links and data timestamps.
- [ ] How it works, disclaimer and accessibility checks.

## Milestone 6 — Release readiness
- [ ] Review valuation accuracy and data completeness.
- [ ] Review public-data terms, attribution, privacy and security.
- [ ] Deploy and verify backend with HTTPS and abuse protection.
- [ ] Choose package identifier, icon, screenshots and privacy policy.
- [ ] Verify current Google Play requirements and build signing configuration.
- [ ] Complete required internal/closed testing and production review.
- [ ] Publish Android v1.0 only after owner approval.

## Future ideas (not committed)

iOS/web releases, additional valuation methods, improved normalization, additional financial metrics and optional user-supplied comparison price. No live-price provider or automated CAPM beta without separate review.

## Working agreement

Codex implements one approved task at a time. The developer reviews changes in IntelliJ, runs tests, and explicitly authorizes commits/pushes and releases. Keep this roadmap and the documentation current.
