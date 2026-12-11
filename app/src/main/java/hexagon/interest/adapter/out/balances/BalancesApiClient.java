package hexagon.interest.adapter.out.balances;

import hexagon.interest.application.port.out.BalanceProvider;
import hexagon.interest.domain.Money;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Objects;

/** Driven adapter that reads end-of-day balances from the external balance API. */
public final class BalancesApiClient implements BalanceProvider {
    private final URI baseUri;
    private final HttpClient httpClient;
    private final Duration requestTimeout;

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
        throw new UnsupportedOperationException("Not implemented yet");
    }
}
