package hexagon.interest.application.service;

import hexagon.interest.application.port.in.PayMonthlyInterest;
import hexagon.interest.application.port.in.PayMonthlyInterestCommand;
import hexagon.interest.application.port.out.accrual.AccrualRepository;
import hexagon.interest.application.port.out.event.InterestEventPublisher;
import hexagon.interest.application.port.out.payout.PayoutRepository;
import hexagon.interest.domain.Accrual;
import hexagon.interest.domain.InterestPaid;
import hexagon.interest.domain.InterestPayout;
import hexagon.interest.domain.Money;
import hexagon.interest.domain.PayoutResult;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

public final class PayMonthlyInterestService implements PayMonthlyInterest {
    private final AccrualRepository accrualRepository;
    private final PayoutRepository payoutRepository;
    private final InterestEventPublisher eventPublisher;

    public PayMonthlyInterestService(
            AccrualRepository accrualRepository,
            PayoutRepository payoutRepository,
            InterestEventPublisher eventPublisher) {
        this.accrualRepository = accrualRepository;
        this.payoutRepository = payoutRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public void pay(PayMonthlyInterestCommand command) {
        Objects.requireNonNull(command, "command");

        List<Accrual> accruals = accrualRepository.findForMonth(command.accountId(), command.month());

        var payouts = accruals.stream()
                .collect(Collectors.toMap(accrual -> accrual.amount().currency(), Accrual::amount, Money::add));

        var payoutResults = payouts.values().stream()
                .map(money -> new InterestPayout(command.accountId(), command.month(), money.roundToMinorUnit()))
                .map(interest -> payoutRepository.save(interest))
                .toList();

        var payoutsToPublish = payoutResults.stream()
                .filter(PayoutResult.NewlyPaid.class::isInstance)
                .toList();

        payoutsToPublish.stream()
                .map(result -> (PayoutResult.NewlyPaid) result)
                .map(PayoutResult.NewlyPaid::payout)
                .map(interest -> new InterestPaid(command.accountId(), command.month(), interest.amount()))
                .forEach(event -> eventPublisher.publish(event));
    }
}
