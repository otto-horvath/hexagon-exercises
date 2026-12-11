package hexagon.interest.adapter.out.balances;

import java.math.BigDecimal;
import java.util.Currency;

/** The balance API response, reduced to the fields the adapter consumes. */
record BalanceResponse(BigDecimal amount, Currency currency) {}
