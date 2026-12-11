package hexagon.interest.adapter.out.balances;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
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
import hexagon.interest.domain.Money;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Currency;
import org.junit.jupiter.api.Test;

@WireMockTest
class BalancesApiClientTest {
    private static final String ACCOUNT_ID = "account-123";
    private static final Currency GBP = Currency.getInstance("GBP");
    private static final LocalDate DATE = LocalDate.of(2026, 10, 20);

    @Test
    void fetchesTheEndOfDayBalanceForAnAccountCurrencyAndDate(WireMockRuntimeInfo wireMock) {
        stubFor(get(urlPathEqualTo("/balances"))
                .withQueryParam("account", equalTo(ACCOUNT_ID))
                .withQueryParam("currency", equalTo("GBP"))
                .withQueryParam("date", equalTo("2026-10-20"))
                .willReturn(okJson("""
                        {
                          "accountId": "account-123",
                          "currency": "GBP",
                          "date": "2026-10-20",
                          "amount": "36500.00"
                        }
                        """)));

        var client = new BalancesApiClient(
                URI.create(wireMock.getHttpBaseUrl()), HttpClient.newHttpClient(), Duration.ofSeconds(2));

        assertThat(client.balanceFor(ACCOUNT_ID, GBP, DATE)).isEqualTo(new Money(new BigDecimal("36500.00"), GBP));
    }

    @Test
    void reportsAnUnavailableServiceWhenTheCallTimesOut(WireMockRuntimeInfo wireMock) {
        stubFor(get(urlPathEqualTo("/balances")).willReturn(okJson("""
                        {
                          "accountId": "account-123",
                          "currency": "GBP",
                          "date": "2026-10-20",
                          "amount": "36500.00"
                        }
                        """).withFixedDelay(2000)));

        var client = new BalancesApiClient(
                URI.create(wireMock.getHttpBaseUrl()), HttpClient.newHttpClient(), Duration.ofMillis(200));

        assertThatExceptionOfType(ExternalServiceUnavailableException.class)
                .isThrownBy(() -> client.balanceFor(ACCOUNT_ID, GBP, DATE))
                .withCauseInstanceOf(HttpTimeoutException.class);
    }

    @Test
    void reportsAnUnavailableServiceWhenTheApiAnswersWithAnError(WireMockRuntimeInfo wireMock) {
        stubFor(get(urlPathEqualTo("/balances")).willReturn(serverError()));

        var client = new BalancesApiClient(
                URI.create(wireMock.getHttpBaseUrl()), HttpClient.newHttpClient(), Duration.ofSeconds(2));

        assertThatExceptionOfType(ExternalServiceUnavailableException.class)
                .isThrownBy(() -> client.balanceFor(ACCOUNT_ID, GBP, DATE))
                .withMessageContaining("500")
                .withMessageContaining(ACCOUNT_ID);
    }

    @Test
    void reportsAnInterruptionAndKeepsTheInterruptFlag(WireMockRuntimeInfo wireMock) {
        stubFor(get(urlPathEqualTo("/balances")).willReturn(okJson("""
                        {
                          "accountId": "account-123",
                          "currency": "GBP",
                          "date": "2026-10-20",
                          "amount": "36500.00"
                        }
                        """)));

        var client = new BalancesApiClient(
                URI.create(wireMock.getHttpBaseUrl()), HttpClient.newHttpClient(), Duration.ofSeconds(2));

        Thread.currentThread().interrupt();
        try {
            assertThatExceptionOfType(OperationInterruptedException.class)
                    .isThrownBy(() -> client.balanceFor(ACCOUNT_ID, GBP, DATE))
                    .withMessageContaining(ACCOUNT_ID)
                    .withCauseInstanceOf(InterruptedException.class);
            assertThat(Thread.currentThread().isInterrupted()).isTrue();
        } finally {
            Thread.interrupted();
        }
    }
}
