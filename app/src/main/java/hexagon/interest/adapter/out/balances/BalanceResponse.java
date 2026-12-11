package hexagon.interest.adapter.out.balances;

import java.math.BigDecimal;
import java.util.Currency;

public record BalanceResponse(String accountId, Currency currency, String date, BigDecimal amount) {}
