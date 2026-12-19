package com.lakeapps.worthmeter.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.ArrayList;
import java.util.Optional;

@Service
public class SecCompanyFactsService {

    private static final String SEC_URL =
            "https://data.sec.gov/api/xbrl/companyfacts/CIK%s.json";

    private static final int MAX_HISTORY_YEARS = 10;

    private static final String OPERATING_CASH_FLOW =
            "NetCashProvidedByUsedInOperatingActivities";

    private static final String CAPITAL_EXPENDITURES =
            "PaymentsToAcquirePropertyPlantAndEquipment";

    private final JsonMapper jsonMapper;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Value("${sec.user-agent:}")
    private String userAgent;

    public SecCompanyFactsService(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    public record AnnualCashFlow(
            LocalDate start,
            LocalDate end,
            BigDecimal amountUsd,
            LocalDate filed,
            String accessionNumber
    ) {}

    public record AnnualFreeCashFlow(
            LocalDate start,
            LocalDate end,
            BigDecimal operatingCashFlowUsd,
            BigDecimal capitalExpendituresUsd,
            BigDecimal freeCashFlowUsd,
            LocalDate filed,
            String accessionNumber
    ) {}

    public record SharesOutstanding(
            BigDecimal shares,
            LocalDate asOf,
            LocalDate filed,
            String accessionNumber,
            Map<String, BigDecimal> sharesByClass,
            Boolean preferredDetectedOnCover
    ) {
        public SharesOutstanding(BigDecimal shares, LocalDate asOf,
                                 LocalDate filed, String accessionNumber) {
            this(shares, asOf, filed, accessionNumber, Map.of(), null);
        }
    }

    public record BalanceSheetFact(
            BigDecimal amountUsd,
            LocalDate asOf,
            LocalDate filed,
            String accessionNumber
    ) {}

    public record DebtBalances(
            LocalDate asOf,
            LocalDate filed,
            String accessionNumber,
            BigDecimal commercialPaperUsd,
            BigDecimal shortTermBorrowingsUsd,
            BigDecimal currentLongTermDebtUsd,
            BigDecimal noncurrentLongTermDebtUsd
    ) {}

    public String getCompanyFacts(int cik)
            throws IOException, InterruptedException {

        String formattedCik = String.format(Locale.ROOT, "%010d", cik);

        return downloadSecDocument(SEC_URL.formatted(formattedCik));
    }

    public JsonNode getCompanyProfile(int cik)
            throws IOException, InterruptedException {

        String formattedCik = String.format(Locale.ROOT, "%010d", cik);

        String url = "https://data.sec.gov/submissions/CIK%s.json"
                .formatted(formattedCik);

        return jsonMapper.readTree(downloadSecDocument(url));
    }

    private String downloadSecDocument(String url)
            throws IOException, InterruptedException {

        if (userAgent.isBlank()) {
            throw new IllegalStateException("SEC User-Agent is missing");
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("User-Agent", userAgent)
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(
                request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("SEC HTTP error: " + response.statusCode());
        }

        return response.body();
    }

    public static final class ConflictingCashFlow extends RuntimeException {
        private ConflictingCashFlow(String concept, LocalDate end) {
            super("SEC filings show conflicting figures for "
                    + (OPERATING_CASH_FLOW.equals(concept) ? "operating cash flow" : "capital spending")
                    + " for the fiscal year ending " + end
                    + ". WorthMeter can't verify free cash flow for that year.");
        }
    }

    private List<AnnualCashFlow> extractAnnualCashFlows(
            JsonNode root, String concept) {

        JsonNode observations = root
                .path("facts")
                .path("us-gaap")
                .path(concept)
                .path("units")
                .path("USD");

        if (!observations.isArray()) {
            return List.of();
        }

        Map<LocalDate, AnnualCashFlow> annualCashFlows =
                new TreeMap<>(Comparator.reverseOrder());
        var conflicts = new HashSet<LocalDate>();

        for (JsonNode fact : observations) {

            if (!fact.hasNonNull("start") ||
                    !fact.hasNonNull("end") ||
                    !fact.hasNonNull("filed") ||
                    !fact.hasNonNull("accn") ||
                    !fact.hasNonNull("form") ||
                    !fact.hasNonNull("val") ||
                    !fact.get("val").isNumber()) {
                continue;
            }

            String form = fact.get("form").asString();

            if (!form.equals("10-K") && !form.equals("10-K/A")) {
                continue;
            }

            LocalDate start = LocalDate.parse(
                    fact.get("start").asString()
            );

            LocalDate end = LocalDate.parse(
                    fact.get("end").asString()
            );

            LocalDate filed = LocalDate.parse(
                    fact.get("filed").asString()
            );

            long days = ChronoUnit.DAYS.between(start, end) + 1;

            if (days < 350 || days > 380) {
                continue;
            }

            AnnualCashFlow cashFlow = new AnnualCashFlow(
                    start,
                    end,
                    fact.get("val").decimalValue(),
                    filed,
                    fact.get("accn").asString()
            );

            AnnualCashFlow existing = annualCashFlows.get(end);

            if (existing == null || filed.isAfter(existing.filed())) {
                annualCashFlows.put(end, cashFlow);
                conflicts.remove(end);
            } else if (filed.equals(existing.filed())) {
                if (!start.equals(existing.start())
                        || cashFlow.amountUsd().compareTo(existing.amountUsd()) != 0) {
                    conflicts.add(end);
                } else if (cashFlow.accessionNumber().compareTo(existing.accessionNumber()) > 0) {
                    // Keep the source deterministic for identical reports.
                    annualCashFlows.put(end, cashFlow);
                }
            }
        }

        // A later filing can resolve an earlier conflict. Check only the selected years.
        var selected = annualCashFlows.values()
                .stream()
                .limit(MAX_HISTORY_YEARS)
                .toList();
        for (AnnualCashFlow flow : selected) {
            if (conflicts.contains(flow.end())) {
                throw new ConflictingCashFlow(concept, flow.end());
            }
        }
        return selected;
    }

    public List<AnnualCashFlow> getAnnualOperatingCashFlows(int cik)
            throws IOException, InterruptedException {

        JsonNode root = jsonMapper.readTree(getCompanyFacts(cik));

        return extractAnnualCashFlows(root, OPERATING_CASH_FLOW);
    }

    public List<AnnualFreeCashFlow> getAnnualFreeCashFlows(int cik)
            throws IOException, InterruptedException {

        return extractAnnualFreeCashFlows(loadCompanyFacts(cik));
    }

    public JsonNode loadCompanyFacts(int cik) throws IOException, InterruptedException {
        return jsonMapper.readTree(getCompanyFacts(cik));
    }

    public List<AnnualFreeCashFlow> extractAnnualFreeCashFlows(JsonNode root) {
        List<AnnualCashFlow> operatingCashFlows =
                extractAnnualCashFlows(root, OPERATING_CASH_FLOW);

        List<AnnualCashFlow> capitalExpenditures =
                extractAnnualCashFlows(root, CAPITAL_EXPENDITURES);

        List<AnnualFreeCashFlow> results = new ArrayList<>();

        for (AnnualCashFlow ocf : operatingCashFlows) {

            AnnualCashFlow capex = capitalExpenditures.stream()
                    .filter(item -> item.start().equals(ocf.start()))
                    .filter(item -> item.end().equals(ocf.end()))
                    .filter(item -> item.accessionNumber()
                            .equals(ocf.accessionNumber()))
                    .filter(item -> item.amountUsd().signum() >= 0)
                    .findFirst()
                    .orElse(null);

            BigDecimal capexUsd =
                    capex == null ? null : capex.amountUsd();

            BigDecimal fcfUsd = capexUsd == null
                    ? null
                    : ocf.amountUsd().subtract(capexUsd);

            results.add(new AnnualFreeCashFlow(
                    ocf.start(),
                    ocf.end(),
                    ocf.amountUsd(),
                    capexUsd,
                    fcfUsd,
                    ocf.filed(),
                    ocf.accessionNumber()
            ));
        }

        return List.copyOf(results);
    }

    public Optional<SharesOutstanding> getLatestSharesOutstanding(
            SecTickerService.Company company) throws IOException, InterruptedException {
        int cik = company.cik();
        if (!SecShareClasses.reviewed(cik)) return getCompanyWideShares(loadCompanyFacts(cik));
        if (!SecShareClasses.supports(cik, company.ticker())) return Optional.empty();
        return readClassShares(cik, getCompanyProfile(cik));
    }

    public Optional<SharesOutstanding> getLatestSharesOutstanding(
            SecTickerService.Company company, JsonNode profile, JsonNode facts)
            throws IOException, InterruptedException {

        int cik = company.cik();
        if (SecShareClasses.reviewed(cik)) {
            if (!SecShareClasses.supports(cik, company.ticker())) return Optional.empty();
            return readClassShares(cik, profile);
        }
        return getCompanyWideShares(facts);
    }

    private record Report(String accession, String document,
                          LocalDate periodEnd, LocalDate filed) {}

    private Optional<Report> latestReport(JsonNode profile) {
        JsonNode recent = profile.path("filings").path("recent");
        JsonNode forms = recent.path("form");
        if (!forms.isArray()) return Optional.empty();

        Report latest = null;
        for (int i = 0; i < forms.size(); i++) {
            String form = forms.path(i).asString("");
            if (!List.of("10-K", "10-K/A", "10-Q", "10-Q/A").contains(form)) continue;
            try {
                Report report = new Report(
                        recent.path("accessionNumber").path(i).asString(""),
                        recent.path("primaryDocument").path(i).asString(""),
                        LocalDate.parse(recent.path("reportDate").path(i).asString("")),
                        LocalDate.parse(recent.path("filingDate").path(i).asString("")));
                if (latest == null || report.periodEnd().isAfter(latest.periodEnd())
                        || (report.periodEnd().equals(latest.periodEnd())
                            && report.filed().isAfter(latest.filed()))) {
                    latest = report;
                }
            } catch (DateTimeParseException e) {
                return Optional.empty();
            }
        }
        return Optional.ofNullable(latest);
    }

    private Optional<SharesOutstanding> readClassShares(int cik, JsonNode profile)
            throws IOException, InterruptedException {
        Optional<Report> latest = latestReport(profile);
        if (latest.isEmpty()) return Optional.empty();
        Report report = latest.get();
        if (!report.accession().matches("[0-9]{10}-[0-9]{2}-[0-9]{6}")
                || !report.document().matches("[A-Za-z0-9_-]+[.]htm")
                || report.periodEnd().isAfter(report.filed())
                || report.filed().isAfter(LocalDate.now())) return Optional.empty();

        String url = "https://www.sec.gov/Archives/edgar/data/"
                + cik + "/" + report.accession().replace("-", "") + "/"
                + report.document().replace(".htm", "_htm.xml");
        String xml = downloadSecDocument(url);
        return SecShareClasses.read(xml, cik, report.periodEnd(), report.filed())
                .map(counts -> new SharesOutstanding(counts.total(), counts.date(),
                        report.filed(), report.accession(), counts.byClass(),
                        counts.preferredDetected()));
    }

    private Optional<SharesOutstanding> getCompanyWideShares(JsonNode root) {

        JsonNode observations = root
                .path("facts")
                .path("dei")
                .path("EntityCommonStockSharesOutstanding")
                .path("units")
                .path("shares");

        if (!observations.isArray()) {
            return Optional.empty();
        }

        SharesOutstanding latest = null;
        boolean conflictingLatest = false;

        for (JsonNode fact : observations) {

            if (!fact.hasNonNull("end") ||
                    !fact.hasNonNull("filed") ||
                    !fact.hasNonNull("accn") ||
                    !fact.hasNonNull("form") ||
                    !fact.hasNonNull("val") ||
                    !fact.get("val").isNumber()) {
                continue;
            }

            String form = fact.get("form").asString();

            if (!form.equals("10-K") &&
                    !form.equals("10-K/A") &&
                    !form.equals("10-Q") &&
                    !form.equals("10-Q/A")) {
                continue;
            }

            LocalDate asOf = LocalDate.parse(
                    fact.get("end").asString()
            );

            LocalDate filed = LocalDate.parse(
                    fact.get("filed").asString()
            );

            BigDecimal shares = fact.get("val").decimalValue();

            if (shares.signum() <= 0 ||
                    shares.stripTrailingZeros().scale() > 0 ||
                    asOf.isAfter(filed)) {
                continue;
            }

            if (latest == null ||
                    asOf.isAfter(latest.asOf()) ||
                    (asOf.equals(latest.asOf()) &&
                            filed.isAfter(latest.filed()))) {

                latest = new SharesOutstanding(
                        shares,
                        asOf,
                        filed,
                        fact.get("accn").asString()
                );

                conflictingLatest = false;

            } else if (asOf.equals(latest.asOf()) &&
                    filed.equals(latest.filed()) &&
                    shares.compareTo(latest.shares()) != 0) {

                conflictingLatest = true;
            }
        }

        if (conflictingLatest) {
            return Optional.empty();
        }

        return Optional.ofNullable(latest);
    }

    private Optional<BalanceSheetFact> extractLatestBalanceSheetFact(
            JsonNode root,
            String concept,
            BalanceSheetFact reference) {

        JsonNode observations = root
                .path("facts")
                .path("us-gaap")
                .path(concept)
                .path("units")
                .path("USD");

        if (!observations.isArray()) {
            return Optional.empty();
        }

        BalanceSheetFact latest = null;

        for (JsonNode fact : observations) {

            if (!fact.hasNonNull("end") ||
                    !fact.hasNonNull("filed") ||
                    !fact.hasNonNull("accn") ||
                    !fact.hasNonNull("form") ||
                    !fact.hasNonNull("val") ||
                    !fact.get("val").isNumber() ||
                    fact.hasNonNull("start")) {
                continue;
            }

            String form = fact.get("form").asString();

            if (!form.equals("10-K") &&
                    !form.equals("10-K/A") &&
                    !form.equals("10-Q") &&
                    !form.equals("10-Q/A")) {
                continue;
            }

            LocalDate asOf = LocalDate.parse(
                    fact.get("end").asString()
            );

            LocalDate filed = LocalDate.parse(
                    fact.get("filed").asString()
            );

            if (reference != null &&
                    (!asOf.equals(reference.asOf()) ||
                            !filed.equals(reference.filed()) ||
                            !fact.get("accn").asString()
                                    .equals(reference.accessionNumber()))) {
                continue;
            }

            BigDecimal amount = fact.get("val").decimalValue();

            if (amount.signum() < 0 || asOf.isAfter(filed)) {
                continue;
            }

            if (latest == null ||
                    asOf.isAfter(latest.asOf()) ||
                    (asOf.equals(latest.asOf()) &&
                            filed.isAfter(latest.filed()))) {

                latest = new BalanceSheetFact(
                        amount,
                        asOf,
                        filed,
                        fact.get("accn").asString()
                );
            }
        }

        return Optional.ofNullable(latest);
    }

    private Optional<BalanceSheetFact> extractLatestBalanceSheetFact(
            JsonNode root, String concept) {

        return extractLatestBalanceSheetFact(root, concept, null);
    }

    public Optional<BalanceSheetFact> getLatestCashAndCashEquivalents(int cik)
            throws IOException, InterruptedException {

        JsonNode root = jsonMapper.readTree(getCompanyFacts(cik));

        return extractLatestBalanceSheetFact(
                root,
                "CashAndCashEquivalentsAtCarryingValue"
        );
    }

    public Optional<DebtBalances> getDebtBalances(int cik)
            throws IOException, InterruptedException {

        JsonNode root = jsonMapper.readTree(getCompanyFacts(cik));

        Optional<BalanceSheetFact> cash =
                extractLatestBalanceSheetFact(
                        root,
                        "CashAndCashEquivalentsAtCarryingValue"
                );

        if (cash.isEmpty()) {
            return Optional.empty();
        }

        BalanceSheetFact reference = cash.get();

        BigDecimal commercialPaper =
                extractLatestBalanceSheetFact(
                        root, "CommercialPaper", reference)
                        .map(BalanceSheetFact::amountUsd)
                        .orElse(null);

        BigDecimal shortTermBorrowings =
                extractLatestBalanceSheetFact(
                        root, "ShortTermBorrowings", reference)
                        .map(BalanceSheetFact::amountUsd)
                        .orElse(null);

        BigDecimal currentLongTermDebt =
                extractLatestBalanceSheetFact(
                        root, "LongTermDebtCurrent", reference)
                        .map(BalanceSheetFact::amountUsd)
                        .orElse(null);

        BigDecimal noncurrentLongTermDebt =
                extractLatestBalanceSheetFact(
                        root, "LongTermDebtNoncurrent", reference)
                        .map(BalanceSheetFact::amountUsd)
                        .orElse(null);

        if (commercialPaper == null &&
                shortTermBorrowings == null &&
                currentLongTermDebt == null &&
                noncurrentLongTermDebt == null) {

            return Optional.empty();
        }

        return Optional.of(new DebtBalances(
                reference.asOf(),
                reference.filed(),
                reference.accessionNumber(),
                commercialPaper,
                shortTermBorrowings,
                currentLongTermDebt,
                noncurrentLongTermDebt
        ));
    }
}