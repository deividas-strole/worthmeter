# WorthMeter Backend

Java 21 and Spring Boot 4.2.0, with Maven 3.10.2 pinned by the Maven Wrapper.

Responsibilities:
- Resolve company tickers to SEC CIK identifiers.
- Retrieve, normalize and cache SEC EDGAR financial statements.
- Retrieve the US Treasury 10-year yield.
- Validate financial data and expose provenance and reporting dates.
- Serve normalized JSON to the mobile application.

## Local setup

From this directory in PowerShell, set `JAVA_HOME` to your JDK 21 directory if needed:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
.\mvnw.cmd verify
.\mvnw.cmd spring-boot:run
```

The starter listens on port 8080. A request to `/` returns HTTP 404 until routes are added. The context test starts Spring without contacting upstream services. On macOS or Linux, use `bash ./mvnw` with the same goals.
