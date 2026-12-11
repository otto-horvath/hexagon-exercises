package hexagon.interest.adapter.out.rates;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.notFound;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.serverError;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import hexagon.interest.application.port.out.error.ExternalServiceUnavailableException;
import hexagon.interest.application.port.out.error.OperationInterruptedException;
import hexagon.interest.application.port.out.rate.RateNotFoundException;
import hexagon.interest.domain.AnnualRate;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Currency;
import org.junit.jupiter.api.Test;

@WireMockTest
class RatesApiClientTest {
    private static final Currency GBP = Currency.getInstance("GBP");
    private static final LocalDate DATE = LocalDate.of(2026, 10, 20);

    @Test
    void fetchesTheAnnualRateForACurrencyOnADate(WireMockRuntimeInfo wireMock) {
        stubFor(get(urlPathEqualTo("/rates"))
                .withQueryParam("currency", equalTo("GBP"))
                .withQueryParam("date", equalTo("2026-10-20"))
                .willReturn(okJson("""
                        {
                          "currency": "GBP",
                          "annualRate": "0.0425",
                          "effectiveFrom": "2026-10-20"
                        }
                        """)));

        var client = new RatesApiClient(
                URI.create(wireMock.getHttpBaseUrl()), HttpClient.newHttpClient(), Duration.ofSeconds(2));

        assertThat(client.rateFor(GBP, DATE)).isEqualTo(new AnnualRate(new BigDecimal("0.0425")));
    }

    @Test
    void reportsAnUnavailableServiceWhenTheCallTimesOut(WireMockRuntimeInfo wireMock) {
        stubFor(get(urlPathEqualTo("/rates")).willReturn(okJson("""
                        {
                          "currency": "GBP",
                          "annualRate": "0.0425",
                          "effectiveFrom": "2026-10-20"
                        }
                        """).withFixedDelay(2000)));

        var client = new RatesApiClient(
                URI.create(wireMock.getHttpBaseUrl()), HttpClient.newHttpClient(), Duration.ofMillis(200));

        assertThatExceptionOfType(ExternalServiceUnavailableException.class)
                .isThrownBy(() -> client.rateFor(GBP, DATE))
                .withCauseInstanceOf(HttpTimeoutException.class);
    }

    @Test
    void reportsAMissingRateWhenTheServiceHasNoneForTheRequestedCurrencyAndDate(WireMockRuntimeInfo wireMock) {
        stubFor(get(urlPathEqualTo("/rates"))
                .withQueryParam("currency", equalTo("GBP"))
                .withQueryParam("date", equalTo("2026-10-21"))
                .willReturn(notFound()));

        var client = new RatesApiClient(
                URI.create(wireMock.getHttpBaseUrl()), HttpClient.newHttpClient(), Duration.ofSeconds(2));

        assertThatExceptionOfType(RateNotFoundException.class)
                .isThrownBy(() -> client.rateFor(GBP, LocalDate.of(2026, 10, 21)))
                .withMessageContaining("GBP")
                .withMessageContaining("2026-10-21");
    }

    @Test
    void reportsAnUnavailableServiceWhenTheApiAnswersWithAnError(WireMockRuntimeInfo wireMock) {
        stubFor(get(urlPathEqualTo("/rates")).willReturn(serverError()));

        var client = new RatesApiClient(
                URI.create(wireMock.getHttpBaseUrl()), HttpClient.newHttpClient(), Duration.ofSeconds(2));

        assertThatExceptionOfType(ExternalServiceUnavailableException.class)
                .isThrownBy(() -> client.rateFor(GBP, DATE))
                .withMessageContaining("500")
                .withMessageContaining("GBP");
    }

    @Test
    void reportsAnInterruptionAndKeepsTheInterruptFlag(WireMockRuntimeInfo wireMock) {
        stubFor(get(urlPathEqualTo("/rates")).willReturn(okJson("""
                        {
                          "currency": "GBP",
                          "annualRate": "0.0425",
                          "effectiveFrom": "2026-10-20"
                        }
                        """)));

        var client = new RatesApiClient(
                URI.create(wireMock.getHttpBaseUrl()), HttpClient.newHttpClient(), Duration.ofSeconds(2));

        Thread.currentThread().interrupt();
        try {
            assertThatExceptionOfType(OperationInterruptedException.class)
                    .isThrownBy(() -> client.rateFor(GBP, DATE))
                    .withMessageContaining("GBP")
                    .withCauseInstanceOf(InterruptedException.class);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
