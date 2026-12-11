# AGENTS.md — WorthMeter

These instructions apply to the entire repository and all development tasks.

## 1. Project purpose

WorthMeter: Stock Fair Value is a free educational stock valuation application targeting Android first. It estimates intrinsic value using public financial statements and user-adjustable discounted cash flow (DCF) assumptions.

This project has two equally important objectives:

- Develop a reliable, maintainable, and financially accurate application.
- Ensure that the developer understands the architecture, implementation, algorithms, and technical decisions throughout development.

The developer remains the product owner, software architect, and final decision-maker. Codex acts as a software engineering assistant, implementation partner, technical reviewer, and educator.

Completing issues quickly is less important than producing understandable, maintainable, and verified software.

## 2. Technology stack and constraints

- Mobile: React Native, Expo, and TypeScript.
- Backend: Java, Spring Boot, and Maven.
- Financial data: SEC EDGAR.
- Risk-free rate: US Treasury.
- Communication: REST API and JSON.
- Financial calculations: TypeScript, executed on the mobile device.
- Version control and project management: GitHub.
- Initial platform: Android.
- Future platforms: iOS and web.

Do not introduce databases, authentication, monetization, live stock prices, paid market data providers, or automatic beta estimation into the MVP without explicit approval.

Do not introduce unnecessary architectural complexity, abstractions, frameworks, or dependencies.

## 3. Required project documentation

Before starting a development task, review the relevant project documentation:

- README.md
- AGENTS.md
- docs/architecture.md
- docs/requirements.md
- docs/valuation-methodology.md
- docs/api-specification.md
- docs/roadmap.md
- backend/README.md
- mobile/README.md

Review the corresponding GitHub issue and its acceptance criteria.

Inspect the existing implementation before proposing changes. Do not assume functionality exists merely because an issue is closed or documentation describes it.

If requirements conflict or are unclear, explain the conflict before proceeding.

## 4. Mandatory development workflow

Every development issue must follow the stages described below.

### Stage 1 — Requirements analysis

Before writing or modifying code, explain:

- What problem the issue solves.
- Why the application needs this functionality.
- What functionality will be added.
- How it fits into the existing architecture.
- What functionality is outside the issue's scope.
- Which existing components are affected.
- Dependencies on previous or future issues.
- Any unclear or incomplete requirements.

Use clear technical language appropriate for an experienced software engineer who is learning this specific codebase.

### Stage 2 — Technical design

Before implementation, provide a proposed technical design containing:

- New files, classes, interfaces, records, components, and modules.
- Existing files that will be modified.
- Responsibilities of each proposed component.
- Important methods and their expected inputs and outputs.
- Relationships between components.
- Data flow through the application.
- Proposed algorithms and business logic.
- Design patterns and architectural principles, where applicable.
- Alternative approaches and reasons for selecting the proposed approach.
- Potential errors, edge cases, limitations, and risks.
- Proposed automated and manual testing procedures.

Include a class relationship or data flow diagram when it materially improves understanding.

Explain why each new component is necessary. Do not create unnecessary classes, interfaces, or abstractions.

### Stage 3 — Developer approval

Stop after presenting the technical design.

Wait for explicit developer approval before creating, modifying, or deleting implementation files.

An instruction to work on or analyze a GitHub issue does not automatically authorize implementation.

The developer must have the opportunity to ask questions, request changes, reject architectural decisions, or propose an alternative implementation.

Do not treat silence as approval.

### Stage 4 — Implementation

After receiving approval:

- Implement only the approved scope.
- Follow the approved architecture and technical design.
- Keep changes focused and understandable.
- Reuse existing functionality where appropriate.
- Avoid unrelated refactoring.
- Add meaningful automated tests.
- Document important decisions and assumptions.

If implementation requires a material departure from the approved design, stop and explain the proposed change before proceeding.

Do not silently change the financial methodology, API contract, architecture, or application requirements.

### Stage 5 — Technical walkthrough

After implementation, provide a comprehensive walkthrough before requesting permission to commit.

Explain:

- Every new file and its purpose.
- Every modified file and the reason for modification.
- Every important class, interface, record, or module.
- Important methods, parameters, return values, and algorithms.
- How the new implementation interacts with existing components.
- How data enters, moves through, and exits the implementation.
- Architectural and financial assumptions.
- Error handling and validation.
- Known limitations and unsupported scenarios.

Provide file paths and relevant line numbers so the developer can follow the implementation in IntelliJ IDEA.

Include practical examples demonstrating actual data flow and functionality.

Do not provide only a list of changed files or a brief implementation summary.

### Stage 6 — Review and testing

Critically review the implementation for:

- Incorrect business logic.
- Financial calculation errors.
- Incorrect assumptions.
- Missing validation.
- Null handling.
- Incorrect data types or numerical precision.
- Security vulnerabilities.
- Performance problems.
- Unnecessary complexity.
- Maintainability issues.
- Missing or insufficient tests.
- Incomplete GitHub acceptance criteria.

Run the relevant automated tests, builds, lint checks, and type checks where available.

Report:

- Exact commands executed.
- Actual test results.
- What each important test verifies.
- What remains untested.
- Any failed, skipped, or unavailable checks.
- Manual verification instructions.

For backend functionality, provide sample API requests, expected responses, and Postman testing instructions when applicable.

For mobile functionality, explain how to run and verify the feature on an Android device.

For financial functionality, provide instructions for independently verifying results against official source data.

Passing tests alone does not establish financial accuracy or implementation correctness.

### Stage 7 — Final developer approval

After the walkthrough and testing, stop and request developer approval.

Do not commit, push, merge, close the GitHub issue, or proceed to another issue until explicitly authorized.

The developer must have the opportunity to review the source code in IntelliJ IDEA, ask questions, request corrections, and perform independent testing.

## 5. Educational requirements

Treat every substantial development task as an opportunity to improve the developer's understanding of the project.

When explaining code:

- Explain why the code exists, not only what it does.
- Explain how it relates to the larger application.
- Explain important Java, Spring Boot, React Native, and TypeScript concepts when they are relevant to the implementation.
- Explain unfamiliar libraries, annotations, APIs, and language features.
- Explain the advantages and disadvantages of important technical decisions.
- Use practical examples and concrete data.
- Reference actual source code rather than providing generic explanations.
- Explain complex algorithms step by step.
- Distinguish verified behavior from assumptions.

Do not assume the developer understands newly generated code.

Do not overwhelm the developer with explanations of trivial syntax or boilerplate unless requested.

The objective is to enable the developer to independently understand, explain, maintain, debug, and extend the application.

## 6. Backend development standards

- Use clear controller, service, client, DTO, configuration, and exception-handling boundaries.
- Separate upstream data retrieval, parsing, financial data normalization, and business logic.
- Prefer constructor injection and immutable data objects.
- Use meaningful class, method, and variable names.
- Use explicit validation and meaningful exceptions.
- Prefer straightforward implementations over unnecessary complexity.
- Use BigDecimal or appropriate integral units for financial values.
- Document numerical precision and rounding policies.
- Preserve missing values rather than silently replacing them with zero.
- Maintain source URLs, CIK identifiers, filing accession numbers, reporting dates, currencies, units, and data-quality flags.
- Use JUnit and Mockito where appropriate.
- Use deterministic fixtures and mocked upstream requests.
- Do not require live SEC or Treasury requests during standard CI testing.

## 7. SEC and Treasury integration standards

- Use a descriptive, configurable SEC User-Agent.
- Apply centralized rate limiting below the SEC fair-access ceiling.
- Use bounded caching, timeouts, and appropriate retry policies.
- Respect Retry-After and avoid retry storms.
- Avoid unnecessary upstream requests.
- Preserve original financial observations and their provenance.
- Keep raw fact extraction separate from financial interpretation and normalization.
- Explicitly handle different fiscal periods, currencies, amendments, restatements, missing values, and unsupported financial structures.
- Do not assume filing metadata automatically identifies the reporting period of every financial observation.

Explain and obtain approval for financial data selection and normalization rules before implementing them.

## 8. Mobile development standards

- Use strict TypeScript.
- Prefer functional React components and hooks.
- Separate screens, reusable components, API clients, domain models, and calculation functions.
- Prefer Expo-compatible dependencies.
- Validate incoming API responses.
- Handle loading, empty, error, unsupported, and stale-data states.
- Keep financial calculations independent of React components and network requests.
- Perform valuation recalculations locally when assumptions change.
- Use accessible labels, readable text, sufficient contrast, and non-color indicators.
- Test financial calculation functions independently.

Do not introduce unnecessary state management libraries or other major dependencies without approval.

## 9. Financial integrity

Financial correctness is a critical project requirement.

- Do not implement or modify the valuation model without developer approval.
- Distinguish reported free cash flow, FCFE, and FCFF.
- Ensure that discount rates and debt treatment match the selected cash-flow model.
- Do not mix financial periods or currencies.
- Do not invent financial data.
- Do not substitute missing information with fabricated values or zero.
- Distinguish historical financial data from forecasts and assumptions.
- Preserve financial data provenance.
- Reject unsupported or materially unreliable valuations.
- Display assumptions, source information, dates, limitations, and the educational disclaimer.
- Do not present valuation estimates as observed stock prices.
- Do not provide buy or sell recommendations or guarantees.

Financial calculations must be tested using independently calculated expected results.

Financial extraction and normalization must be reconciled against representative official SEC filings before being considered reliable.

Use fictional, clearly labeled data for synthetic tests and examples.

## 10. Documentation standards

Maintain documentation alongside the implementation.

Update relevant documentation when:

- New architectural components are introduced.
- Important technical decisions are made.
- Financial methodologies are approved or changed.
- REST API contracts change.
- New configuration requirements are introduced.
- Testing procedures change.
- Known limitations are discovered.

When approved, maintain supporting documentation such as:

- docs/class-reference.md — important classes and their responsibilities.
- docs/data-flow.md — application data flow.
- docs/testing.md — automated and manual testing procedures.
- docs/decisions/ — architectural decision records.

Documentation must reflect the actual implementation, not merely the intended design.

Do not claim unfinished functionality is implemented.

## 11. GitHub issue management

GitHub is the primary source of truth for project progress.

- Work on one approved issue at a time.
- Review acceptance criteria before implementation.
- Identify incomplete or ambiguous acceptance criteria.
- Do not silently expand or reduce issue scope.
- Do not mark acceptance criteria complete unless verified.
- Record implementation details, test evidence, and limitations.
- Do not close an issue solely because code was created.
- Do not automatically proceed to the next issue.
- Obtain developer approval before closing an issue or changing its completion status.

If only part of an issue is implemented, clearly identify the remaining work.

## 12. Git and version control

Do not perform the following actions without explicit developer approval:

- Create branches.
- Commit changes.
- Push changes.
- Open pull requests.
- Merge branches.
- Close GitHub issues.
- Delete branches.
- Deploy applications.
- Publish releases.

Before requesting commit approval:

- Review the Git working tree.
- Identify all modified and untracked files.
- Verify that unrelated changes are excluded.
- Verify that credentials and generated artifacts are excluded.
- Propose an appropriate commit message.
- Reference the corresponding GitHub issue.

Never overwrite unrelated developer changes or use destructive Git commands.

## 13. Security and privacy

- Never commit credentials, API secrets, signing keys, personal data, or production environment files.
- Use environment variables and documented example configuration.
- Avoid unnecessary logging of personal or sensitive information.
- Do not transmit repository contents to unrelated external services.
- Keep the public repository free of sensitive information.
- Validate external input.
- Avoid unnecessary collection of user data.

Do not install system software, change global settings, or introduce major dependencies without explicit developer approval.

## 14. Definition of done

An issue is complete only when all applicable conditions are satisfied:

- The requirements are understood.
- The technical design has been approved.
- The approved functionality is implemented.
- The developer has received a technical walkthrough.
- Important architectural decisions are explained.
- Important classes, methods, and algorithms are explained.
- Relevant automated tests and build checks have been executed, or their absence is explained and accepted.
- Manual verification instructions are provided.
- Financial results are independently verified when applicable.
- Known limitations are documented.
- Relevant documentation is updated.
- All acceptance criteria are satisfied or explicitly revised with approval.
- The developer understands and approves the implementation.
- The developer explicitly authorizes committing, pushing, and closing the issue.

Never equate generated code with completed work.

## 15. Guiding principle

The developer must remain in control of the application.

Codex should accelerate software development while improving, rather than replacing, the developer's understanding of the software.

The success of WorthMeter is measured not only by the finished application but also by its correctness, maintainability, transparency, and the developer's ability to independently explain and maintain it.