package com.worthmeter.backend.financials;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.worthmeter.backend.sec.SecCompanyData;
import com.worthmeter.backend.sec.SecCompanyDataService;

@SpringBootTest
class CompanyFinancialsServiceTests {
    private static final String CIK = "0000000017";
    private static final LocalDate AS_OF = LocalDate.parse("2026-03-01");

    @MockitoBean
    private SecCompanyDataService sec;

    @Autowired
    private CompanyFinancialsService service;

    @Test
    void exposesSupportedHistoricalFactsThroughInternalService() {
        when(sec.submissions(CIK)).thenReturn(document("""
                {"filings":{"recent":{"accessionNumber":["0000000017-26-000001"],"form":["10-K"],
                   "filingDate":["2026-02-15"],"reportDate":["2025-12-31"],"primaryDocument":["annual.htm"]}}}
                """));
        when(sec.companyFacts(CIK)).thenReturn(document("""
                {"facts":{"us-gaap":{
                  "NetCashProvidedByUsedInOperatingActivities":{"units":{"USD":[
                    {"start":"2025-01-01","end":"2025-12-31","val":100,"accn":"0000000017-26-000001"}]}},
                  "PaymentsToAcquirePropertyPlantAndEquipment":{"units":{"USD":[
                    {"start":"2025-01-01","end":"2025-12-31","val":20,"accn":"0000000017-26-000001"}]}},
                  "CashAndCashEquivalentsAtCarryingValue":{"units":{"USD":[
                    {"end":"2025-12-31","val":22,"accn":"0000000017-26-000001"}]}}
                }}}
                """));
        var result = service.load(CIK, "EXMP", AS_OF, null);
        assertThat(result.annual()).hasSize(1);
        assertThat(result.annual().getFirst().reportedFcf()).isEqualByComparingTo("80");
        assertThat(result.annual().getFirst().operatingCashFlow().filingSource().toString())
                .endsWith("/000000001726000001/annual.htm");
        assertThat(result.balances()).hasSize(1);
        assertThat(result.balances().getFirst().amount()).isEqualByComparingTo("22");
        assertThat(result.eligibleBaseFcfe()).isNull();
        assertThat(result.reasons()).contains(CompanyFinancials.Reason.UNVERIFIED_LISTING);
    }

    @Test
    void validatesInputBeforeCallingSec() {
        assertThatThrownBy(() -> service.load("17", "EXMP", AS_OF, null))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(sec);
    }

    private static SecCompanyData document(String json) {
        return new SecCompanyData(CIK, "Fictional Example Corporation",
                URI.create("https://example.org/sec"), Instant.EPOCH, json);
    }
}
