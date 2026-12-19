# WorthMeter

**Stock Fair Value Calculator**

WorthMeter is an educational mobile application designed to help investors estimate the intrinsic value of a stock using discounted cash flow (DCF) analysis and publicly available financial data from the U.S. Securities and Exchange Commission (SEC).

**What could one share be worth?** [See how WorthMeter turns SEC filings into an estimate](HOW_IT_WORKS.md), which assumptions matter and why some companies have no estimate.

[![Status](https://img.shields.io/badge/status-in%20development-blue)](https://github.com/deividas-strole/worthmeter)
![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2-green)
![Platform](https://img.shields.io/badge/platform-Android%20first-brightgreen)

## Features

The initial release is planned to include:

- Search publicly traded companies by stock ticker.
- Retrieve company financial statements from SEC EDGAR.
- Estimate fair value per share using a DCF model.
- Display estimated fair value through a simple, intuitive valuation meter.
- Provide transparent valuation assumptions and financial data sources.

WorthMeter is designed to be free at launch and does not depend on a real-time stock price feed for its intrinsic value calculations.

## Technology Stack

| Component | Technology |
| --- | --- |
| Backend | Java 21, Spring Boot 4.2, Spring MVC |
| Build tool | Maven |
| Mobile application (planned) | React Native, Expo, TypeScript |
| Financial data | SEC EDGAR APIs and public datasets |
| Valuation methodology | Discounted cash flow (DCF) |
| Initial platform | Android |

## Project Structure

```text
worthmeter/
├── backend/        # Spring Boot REST API and financial data services
├── .gitignore
└── README.md
```

The mobile application will be added as development progresses.

## Getting Started

### Prerequisites

- JDK 21
- Git
- Internet access to retrieve SEC data

The backend includes the Maven Wrapper, so a separate Maven installation is not required.

### Run the Backend

Clone the repository:

```bash
git clone https://github.com/deividas-strole/worthmeter.git
cd worthmeter/backend
```

Configure an SEC User-Agent containing an application or organization name and a valid contact email. Replace the example email below with your own contact information.

**Windows (PowerShell)**

```powershell
$env:SEC_USER_AGENT = "WorthMeter contact@example.com"
.\mvnw.cmd spring-boot:run
```

**macOS / Linux**

```bash
export SEC_USER_AGENT="WorthMeter contact@example.com"
./mvnw spring-boot:run
```

The backend runs at `http://localhost:8080` by default.

### Available API

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | `/api/companies/tickers` | Retrieves the SEC company ticker directory as JSON. |

Example request:

```bash
curl http://localhost:8080/api/companies/tickers
```

### Run Backend Tests

From the `backend` directory:

- Windows: `./mvnw.cmd test` (or `.\mvnw.cmd test` in PowerShell)
- macOS / Linux: `./mvnw test`

## Data Sources

- [SEC EDGAR](https://www.sec.gov/edgar/search/) — public company filings and disclosures.
- [SEC EDGAR APIs](https://www.sec.gov/search-filings/edgar-application-programming-interfaces) — company financial facts and filing information.
- [SEC Company Ticker Directory](https://www.sec.gov/files/company_tickers.json) — mapping of stock tickers to company names and CIK identifiers.

The ticker directory integration is implemented. Financial statement retrieval and valuation functionality are planned for subsequent development stages. The project is independent of and is not endorsed by the SEC.

## Development Roadmap

- [x] Initialize Spring Boot backend.
- [x] Integrate the SEC company ticker directory.
- [ ] Implement company search and lookup.
- [ ] Retrieve and normalize historical financial data.
- [ ] Implement the DCF valuation engine.
- [ ] Develop the mobile application and valuation meter.
- [ ] Test financial calculations and application behavior.
- [ ] Prepare the initial Google Play release.

## Disclaimer

WorthMeter is intended for educational and informational purposes only. Valuations are estimates based on financial data and assumptions, not guaranteed market prices or predictions. The application does not provide personalized investment advice or recommendations to buy or sell securities.

## Developer

**Deividas Strole | Lake Apps**

- Website: [deividasstrole.com](https://deividasstrole.com/)
- GitHub: [deividas-strole](https://github.com/deividas-strole)

---

Built by **Lake Apps** to make financial analysis more accessible.
