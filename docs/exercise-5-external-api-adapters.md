# Exercise 5 — External API adapters

Exercise 5 replaced the in-memory fakes behind the driven ports with real
HTTP clients: `RatesApiClient` and `BalancesApiClient` call the external rates
and balance APIs, translate their JSON into domain types, and turn both HTTP
statuses and transport failures into named exceptions. Nothing in `domain` or
`application` changed to make this possible — only the driven edge grew.

## What we learned

### A driven adapter translates, it does not decide

Both clients implement an existing port: `InterestRateProvider` and
`BalanceProvider`. `AccrueInterestService` cannot tell whether the rate came
from a fake or from an HTTP call, which is the test of a working port: the
adapter is replaceable without reopening the core.

The adapters also stay out of business rules. The rate is returned as the
`AnnualRate` the API published, and the balance as a `Money` with the scale
the API sent. There is no rounding in either client. Rounding to the minor
unit is a payout policy that lives in the domain, and an adapter that rounds
is an adapter that knows too much.

### The external model stops at the boundary

Each API response gets its own record inside the adapter package —
`RateResponse` and `BalanceResponse` — and non-transport values are returned
only as domain types. This is the anti-corruption layer in the small: renaming
an external field changes one record, not the domain.

The records are package-private and model only the fields the adapter
consumes, which is why `effectiveFrom`, `date` and `accountId` are absent even
though the APIs send them. To make that legal, each mapper is configured to
ignore unknown properties once, with the reason in a comment: external APIs add
fields on their own schedule, and a new field is not a contract break. The
alternative — mirror every field and validate what was echoed back — is
stronger, but it needs a failure type for "the service answered about
something else", so it was deferred rather than half-built.

Jackson is confined to `hexagon.interest.adapter.out`. That is not a
convention any more; a new ArchUnit rule fails the build if the domain or the
application ring ever gains a Jackson dependency:

```java
noClasses()
        .that()
        .resideOutsideOfPackage("hexagon.interest.adapter.out..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("com.fasterxml.jackson..");
```

### Precision survives the wire

The balance arrives as `"36500.00"`, and the ACL record holds it as
`BigDecimal`. Parsing it into a `double` and back would have produced
`36500` or `36500.0`, and `Money` is a record, so `equals` compares the scale.
The test caught this early: `new Money(new BigDecimal("36500.00"), GBP)` is not
equal to a money value whose scale is 1. No `setScale` in the adapter, either —
the wire format is preserved exactly as published.

### A status code is a decision, not an error

The JDK has no `HttpStatus` type: `HttpResponse.statusCode()` returns an `int`,
and the set of codes is open, so no enum would be complete. Ruby's
`Net::HTTPSuccess` family has no JDK equivalent. The adapters name the codes
they actually handle and branch on meaning:

```java
return switch (response.statusCode()) {
    case OK -> new AnnualRate(mapper.readValue(response.body(), RateResponse.class).annualRate());
    case NOT_FOUND -> throw new RateNotFoundException(...);
    default -> throw new ExternalServiceUnavailableException(...);
};
```

The lesson that made this necessary: a `404` does not throw. `send` returns
normally with an empty body, Jackson then fails on `""`, and the naive catch
reported the parse failure as "service unavailable". Reading the status before
parsing separates "the service answered no" from "we could not ask".

### Failures need names the core can use

Two kinds of contract failure came out of this exercise, and they live in
different places on purpose:

- `port.out.error` holds the failures that cross ports:
  `ExternalServiceUnavailableException` (transport, timeout, unexpected
  status) and `OperationInterruptedException` (the thread was interrupted).
- `port.out.rate` holds `RateNotFoundException`, because "no rate for this
  currency and date" is part of what `InterestRateProvider` promises, not a
  general infrastructure fact.

All three are unchecked and keep their cause. The core still never sees
`HttpTimeoutException` or an HTTP status code; the difference between a
transient failure and a permanent answer is encoded in the type, which is what
lets a scheduler decide "retry later" against "skip and log" without parsing
message strings.

### Timeouts belong to the request

`HttpRequest.newBuilder(uri).timeout(requestTimeout)` makes the deadline a
constructor dependency of the adapter, not a constant. The test proves it with
a stub that waits two seconds against a two-hundred-millisecond budget, and
asserts the cause is `HttpTimeoutException`, so the original evidence is not
lost in translation.

### Test against a stub server, not a mocked client

`@WireMockTest` starts a real HTTP server on a dynamic port. The stubs match
method, path and query parameters, so the request shape is part of what the
test verifies, and the client is exercised as a client rather than as a
sequence of mocked calls. Nine adapter tests cover two happy paths, timeouts,
`404`, `500`, and interruption on both clients.

### Grouping the ports by capability

`port.out` had grown into a drawer of five interfaces and four exceptions.
It is now one package per driven capability (`accrual`, `balance`, `event`,
`payout`, `rate`) plus `error` for the shared failures. `port.out.rate` reads
1:1 against `adapter.out.rates`, and each exception sits next to the port that
declares it. Annotations do not inherit, so every subpackage carries its own
`@NullMarked` `package-info.java`.

## Discussions and decisions

- Three ways to report failures were on the table: unchecked exceptions
  declared by the port, sealed result types returned by the port, or raw JDK
  exceptions escaping the adapter. We chose unchecked exceptions, because they
  keep the ports and every existing fake unchanged while still giving the core
  a vocabulary that contains no HTTP.
- "Unknown currency" was scoped to *no rate published for that currency and
  date* (`404`), not to an ISO code without a day-count convention. The second
  is a domain rule that already exists in `DayCountConvention`.
- A balances `404` still surfaces as `ExternalServiceUnavailableException`.
  The port has no "no balance for this account and day" outcome, so inventing
  one in the adapter would be a contract change disguised as error mapping.
- Retries are not implemented, although the exercise description names
  timeouts and retries. A retry policy needs a budget and an idempotency story,
  and both belong with the scheduler and the persistent accrual repository of
  exercises 6 and 7 rather than inside a client.
- The two clients duplicate request building and exception translation.
  At two adapters that is acceptable; a base class would couple two unrelated
  APIs more than it saves. A third client is the trigger to revisit.
- The ACL records were first public full mirrors of the payload, with unused
  components (`effectiveFrom`, `date`, `accountId`). They are now
  package-private and model only what the adapter consumes, and the mapper
  ignores unknown properties deliberately. The stronger alternative — mirror
  the payload and validate the echoed currency and date — was rejected for now
  because it needs a "the service answered about something else" failure type.
  It is the better choice once the API contract is owned or negotiable.
- JDK status constants were preferred over pulling in a framework `HttpStatus`
  for four integers.

## Mistakes and how they were fixed

- The first `404` test failed with "service unavailable" because the empty
  error body failed to parse and the `IOException` catch claimed it. The
  status check before parsing fixed the meaning, not just the message.
- `RatesApiClient` translated failures while `BalancesApiClient` still returned
  `null`. No test covered balances, so nothing failed; the asymmetry only
  became visible by reading both. A status branch and a failure test closed it.
- `OperationInterruptedException` forwarded `e.getMessage()`, which is `null`
  for an interruption, so the exception that mattered most for shutdown
  explained the least. The adapters now write the message themselves.
- The `Accept` header was first spelled `Accepts`. The stub does not match on
  headers, so only review caught it.
- The ACL records were public and mirrored fields nothing consumed. The
  evaluation flagged it; the records became package-private and minimal, with
  the leniency made explicit in the mapper instead of implied by the payload.
- A phantom failure — `AnnualRate[value=0]` after the placeholder return was
  removed — came from stale compiled output; `--rerun-tasks` proved the source
  was correct. The lesson was to suspect the build before rewriting working
  code.
- The agent wrote production code in this exercise at the user's request: the
  `URI.create` line, the package move, and the status switch. The user normally
  writes all production code, and the deviation is recorded rather than
  presented as normal.

## Test checkpoints

- Rates: happy path, timeout with `HttpTimeoutException` cause, `404` to
  `RateNotFoundException`, `500` naming the status, interruption restoring the
  flag.
- Balances: happy path with scale preserved, timeout, `500` naming the status
  and account, interruption.
- The eight existing architecture and service tests, and the earlier suites,
  stay green.
- Final result: **56 tests passed**, and `./gradlew build` succeeded.

## A question to carry forward

A timeout is now a named failure, but nothing retries it. Where should retry
live: inside the adapter (invisible to the core, hard to budget), in the
scheduler that drives the use cases, or in a separate policy object? What
happens when a retry succeeds after a partial catch-up run — and what does the
outbox of exercise 6 change about "succeed" for the payout path?

## Further reading

- [JEP 321: HTTP Client API](https://openjdk.org/jeps/321): the design of
  `java.net.http`, including why `HttpClient` is immutable and reusable.
- [Java SE 25 `HttpClient`](https://docs.oracle.com/en/java/javase/25/docs/api/java.net.http/java/net/http/HttpClient.html):
  `send`, `BodyHandlers`, redirects and timeouts.
- [RFC 9110: HTTP Semantics](https://www.rfc-editor.org/rfc/rfc9110.html):
  what `404` and `5xx` actually mean.
- [WireMock documentation](https://wiremock.org/docs/): stub matching, fixed
  delays and JUnit 5 integration.
- [Jackson deserialization features](https://github.com/FasterXML/jackson-databind/wiki/Deserialization-Features):
  `FAIL_ON_UNKNOWN_PROPERTIES` and the rest of the defaults this exercise
  tripped over.
- Eric Evans, [*Domain-Driven Design*](https://www.domainlanguage.com/ddd/)
  (2003): the anti-corruption layer as a boundary translation.
- Brian Goetz et al., [*Java Concurrency in Practice*](https://jcip.net/)
  (2006), ch. 7: restore the interrupt status when you convert an
  `InterruptedException`.
- Michael Nygard,
  [*Release It!*](https://pragprog.com/titles/mnee2/release-it-second-edition/)
  (2nd ed., 2018): timeouts, retries and why an unbounded retry is an outage
  amplifier.
- Alistair Cockburn,
  [*Hexagonal Architecture*](https://alistair.cockburn.us/hexagonal-architecture/):
  drivers and driven actors, the original article.

## Remo's strip

| <img src="assets/remo.svg" width="120" alt="Remo building"> | <img src="assets/remo-red.svg" width="120" alt="Remo red"> | <img src="assets/remo-green.svg" width="120" alt="Remo green"> |
|---|---|---|
| **Built it:** two driven HTTP adapters with a stub-server test suite, an anti-corruption record each, named failures, and Jackson fenced into the adapter ring | **Broke it:** a 404 was reported as "service unavailable" through a parse error, balances still swallowed failures while rates threw, and the interruption message was `null` | **Fixed it:** status switches with named constants, mirrored failure handling and tests for both clients, explicit interruption messages, package-private ACL records that model only what they consume, and an ArchUnit rule; 56 tests green |
