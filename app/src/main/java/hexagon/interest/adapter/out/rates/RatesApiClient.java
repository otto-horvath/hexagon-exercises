package hexagon.interest.adapter.out.rates;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import hexagon.interest.application.port.out.error.ExternalServiceUnavailableException;
import hexagon.interest.application.port.out.error.OperationInterruptedException;
import hexagon.interest.application.port.out.rate.InterestRateProvider;
import hexagon.interest.application.port.out.rate.RateNotFoundException;
import hexagon.interest.domain.AnnualRate;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Currency;
import java.util.Objects;

/** Driven adapter that reads annual rates from the external rates API. */
public final class RatesApiClient implements InterestRateProvider {
    private static final int OK = 200;
    private static final int NOT_FOUND = 404;

    private final URI baseUri;
    private final HttpClient httpClient;
    private final Duration requestTimeout;

    // External APIs add fields on their own schedule; the ACL models what it
    // consumes, so unknown properties are ignored deliberately.
    private final ObjectMapper mapper =
            new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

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
        try {
            var uri = URI.create(baseUri + "/rates?currency=" + currency.getCurrencyCode() + "&date=" + date);

            var request = HttpRequest.newBuilder(uri)
                    .header("Accept", "application/json")
                    .timeout(requestTimeout)
                    .GET()
                    .build();

            var response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            return switch (response.statusCode()) {
                case OK ->
                    new AnnualRate(mapper.readValue(response.body(), RateResponse.class)
                            .annualRate());
                case NOT_FOUND ->
                    throw new RateNotFoundException("Rate not found for currency=" + currency + " on date=" + date);
                default ->
                    throw new ExternalServiceUnavailableException("Rates API answered " + response.statusCode()
                            + " for currency=" + currency + " on date=" + date);
            };

        } catch (IOException e) {
            throw new ExternalServiceUnavailableException(
                    "Failed to fetch rate for currency=" + currency + " on date=" + date, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OperationInterruptedException(
                    "Interrupted while fetching the rate for currency=" + currency + " on date=" + date, e);
        }
    }
}
