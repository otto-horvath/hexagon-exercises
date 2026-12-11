package hexagon.interest.application.port.out.error;

public class OperationInterruptedException extends RuntimeException {
    public OperationInterruptedException(String message, Throwable cause) {
        super(message, cause);
    }
}
