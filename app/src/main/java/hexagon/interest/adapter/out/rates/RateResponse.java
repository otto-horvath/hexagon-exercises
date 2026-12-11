package hexagon.interest.adapter.out.rates;

import java.math.BigDecimal;

/** The rates API response, reduced to the field the adapter consumes. */
record RateResponse(BigDecimal annualRate) {}
