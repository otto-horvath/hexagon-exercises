package hexagon.interest.adapter.out.rates;

import hexagon.interest.application.port.out.InterestRateProvider;
import hexagon.interest.domain.AnnualRate;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Objects;

/** Driven adapter that reads annual rates from the external rates API. */
public final class RatesApiClient implements InterestRateProvider {
    private final URI baseUri;
    private final HttpClient httpClient;
    private final Duration requestTimeout;

    public RatesApiClient(URI baseUri, HttpClient httpClient, Duration requestTimeout) {
        Objects.requireNonNull(baseUri, "baseUri");
        Objects.requireNonNull(httpClient, "httpClient");
        Objects.requireNonNull(requestTimeout, "requestTimeout");

        this.baseUri = baseUri;
        this.httpClient = httpClient;
        this.requestTimeout = requestTimeout;
    }

    @Override
    public AnnualRate rateFor(Currency currency, LocalDate date) {
        throw new UnsupportedOperationException("Not implemented yet");
    }
}
