package hexagon.interest.adapter.out.rates;

import java.math.BigDecimal;
import java.util.Currency;

public record RateResponse(Currency currency, BigDecimal annualRate, String effectiveFrom) {}
