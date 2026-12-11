package hexagon.interest.adapter.out.rates;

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
    private final URI baseUri;
    private final HttpClient httpClient;
    private final Duration requestTimeout;

    private final ObjectMapper mapper = new ObjectMapper();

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

            if (response.statusCode() == 404) {
                throw new RateNotFoundException("Rate not found for currency=" + currency + " on date=" + date);
            }

            var rateResponse = mapper.readValue(response.body(), RateResponse.class);

            return new AnnualRate(rateResponse.annualRate());

        } catch (IOException e) {
            throw new ExternalServiceUnavailableException(
                    "Failed to fetch rate for currency=" + currency + " on date=" + date, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OperationInterruptedException(e.getMessage(), e);
        }
    }
}
