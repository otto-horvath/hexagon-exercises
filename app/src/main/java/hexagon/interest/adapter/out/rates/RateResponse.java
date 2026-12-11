package hexagon.interest.adapter.out.rates;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import java.math.BigDecimal;
import java.util.Currency;

@JsonDeserialize
public record RateResponse(Currency currency, BigDecimal annualRate, String effectiveFrom) {}
