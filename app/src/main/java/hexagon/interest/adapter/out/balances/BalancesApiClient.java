package hexagon.interest.adapter.out.balances;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import hexagon.interest.application.port.out.balance.BalanceProvider;
import hexagon.interest.application.port.out.error.ExternalServiceUnavailableException;
import hexagon.interest.application.port.out.error.OperationInterruptedException;
import hexagon.interest.domain.Money;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Objects;

/**
 * Driven adapter that reads end-of-day balances from the external balance API.
 */
public final class BalancesApiClient implements BalanceProvider {
    private static final int OK = 200;

    private final URI baseUri;
    private final HttpClient httpClient;
    private final Duration requestTimeout;

    // External APIs add fields on their own schedule; the ACL models what it
    // consumes, so unknown properties are ignored deliberately.
    private final ObjectMapper mapper =
            new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public BalancesApiClient(URI baseUri, HttpClient httpClient, Duration requestTimeout) {
        Objects.requireNonNull(baseUri, "baseUri");
        Objects.requireNonNull(httpClient, "httpClient");
        Objects.requireNonNull(requestTimeout, "requestTimeout");

        this.baseUri = baseUri;
        this.httpClient = httpClient;
        this.requestTimeout = requestTimeout;
    }

    @Override
    public Money balanceFor(String accountId, Currency currency, LocalDate date) {
        try {
            var uri =
                    URI.create(baseUri + "/balances?account=" + accountId + "&currency=" + currency + "&date=" + date);

            var request = HttpRequest.newBuilder(uri)
                    .header("Accept", "application/json")
                    .timeout(requestTimeout)
                    .GET()
                    .build();

            var response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            return switch (response.statusCode()) {
                case OK -> {
                    var balance = mapper.readValue(response.body(), BalanceResponse.class);
                    yield new Money(balance.amount(), balance.currency());
                }
                default ->
                    throw new ExternalServiceUnavailableException("Balance API answered " + response.statusCode()
                            + " for account=" + accountId + " on date=" + date);
            };
        } catch (IOException e) {
            throw new ExternalServiceUnavailableException("Failed to load balance for account=" + accountId, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OperationInterruptedException(
                    "Interrupted while loading the balance for account=" + accountId + " on date=" + date, e);
        }
    }
}
