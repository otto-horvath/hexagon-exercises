---
session: 6
title: "Happy path first, then stress the knowledge"
date: 2026-12-11
start: "19:08" # observed, local time (-03:00)
end: "20:30" # observed
active_minutes: 60 # reported
exercise: 5 # observed
phases: [start, guide, evaluate, wrap-up] # observed
mood_start: null # reported: "ok, nothing special", tired after long weeks of company social events and work; no number given
mood_end: 4 # reported
energy: 3 # reported
confidence_before: null # reported: "confidence is good", no number given
confidence_after: 4 # reported
tools:
  - name: OpenCode
    model: deepseek-v4.1-flash
    source: observed
ai:
  helpfulness: 4 # reported
  hints_requested: 4 # observed
  hint_levels: [api, api, api, concept] # observed
  ai_wrote: [scaffold, tests, refactor, docs] # observed; also two production edits at the user's explicit request
  ai_mistakes: 0 # observed: no claim was corrected during the session; two unverified claims are noted below
stack_added: [Jackson 2.23.0, WireMock 3.13.1] # observed, from gradle/libs.versions.toml
tests_passing: 56 # observed
score: 4 # observed, from the exercise evaluation
commits: [7b36cb6, 6ced22d, a2af70f, 9cd3a74, 8a8f582, b8681ef, 8f1c6e0, 733d78f, 756263f, a38afb9, a78a897, 0ce1f17, 2656ad0, 37d0ae9, 587b40e] # observed
claude_usage: null # no Claude Code session used
---

# Session 6 — Happy path first, then stress the knowledge

## Highlights

Exercise 5 was completed and documented. After a six-week break, the session
started by re-reading the repository state: exercises 1–4 solved, 46 tests
green, no driven adapters, and a pending question about failure handling in
the payout service.

The two external fakes became real HTTP adapters. `RatesApiClient` and
`BalancesApiClient` read the rates and balance APIs, translate JSON into
`AnnualRate` and `Money` through package-local anti-corruption records, and
report failure through a small exception vocabulary in `application.port.out`.
The happy paths came first, then timeouts, a missing rate, error statuses and
interruption. `port.out` was reorganised by capability, and a new ArchUnit
rule keeps Jackson inside the adapter ring. Final state: 56 tests green and
`./gradlew build` passing.

## Where AI helped

- Explained the JDK request pipeline in the order the user asked for it:
  `HttpRequest.Builder`, URI composition without a query-param API, and
  `BodyHandler<T>` fixing the response type.
- Named the Jackson traps before they cost time: records deserialize natively,
  `BigDecimal` must come from the string, and `FAIL_ON_UNKNOWN_PROPERTIES`
  would reject the stub payload because of the extra `effectiveFrom` field.
- Separated infrastructure failure from interruption, gave the
  `Thread.currentThread().interrupt()` recipe, and explained why a new
  unchecked type beats reusing "service unavailable".
- Predicted the `404` failure mode (empty body, parse error, misleading
  "unavailable") before the test was written, so the red test was understood
  instead of mysterious.
- Scaffolded the clients, wrote all the new tests, performed the package move
  and the status-switch refactor on request, and wrote the guide and this log.

## Where AI got in the way

- The agent wrote production code twice at the user's explicit request (a
  `URI.create` line, then the package move and status switch), which is a
  deviation from the project rule that the user writes all production code.
  The deviation is recorded rather than normalised.
- The phantom `AnnualRate[value=0]` failure was explained as stale compiled
  output and confirmed only by re-running with `--rerun-tasks`; the diagnosis
  fits, but it was never proven by inspecting the build cache.
- The agent described `@JsonDeserialize` without attributes as inert; that is
  a plausible but unverified reading of Jackson's semantics, and the annotation
  was removed without a test either way.
- Two agent shell attempts failed on zsh syntax (`read -ra`) and needed a
  second pass; noise, not a wrong result.

## Notes

User-reported discoveries and observations:

- The JDK offers no named HTTP status constants or "success" helpers,
  unlike Ruby's `Net::HTTPSuccess` family; the status is a plain `int`.
- The `port.out` package had become a drawer of unrelated types, which led to
  the per-capability layout.
- The error channel was decided deliberately: unchecked exceptions declared by
  the ports, not sealed results and not raw JDK exceptions.
- Retries were consciously deferred to the scheduler and persistence work of
  exercises 6 and 7.
- The anti-corruption records were tightened at wrap-up: package-private, and
  modelling only the fields the adapters consume. Unknown properties are
  ignored deliberately, with the reason in the mapper configuration.

Deferred or open by agreement: a balances `404` has no distinct meaning yet;
a `200` with a malformed body is still reported as "unavailable"; retries are
unimplemented; the two clients duplicate request building until a third
adapter justifies a shared helper.
