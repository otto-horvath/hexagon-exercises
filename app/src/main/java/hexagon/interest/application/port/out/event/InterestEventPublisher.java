package hexagon.interest.application.port.out.event;

import hexagon.interest.domain.InterestPaid;

public interface InterestEventPublisher {
    void publish(InterestPaid event);
}
