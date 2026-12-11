package hexagon.interest.application.port.out.error;

/** Thrown when a driven adapter cannot reach its external service or the call times out. */
public final class ExternalServiceUnavailableException extends RuntimeException {
    public ExternalServiceUnavailableException(String message) {
        super(message);
    }

    public ExternalServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
