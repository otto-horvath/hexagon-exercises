package hexagon.interest.application.port.out.rate;

/** Thrown when the rates service has no rate for the requested currency and date. */
public final class RateNotFoundException extends RuntimeException {
    public RateNotFoundException(String message) {
        super(message);
    }
}
