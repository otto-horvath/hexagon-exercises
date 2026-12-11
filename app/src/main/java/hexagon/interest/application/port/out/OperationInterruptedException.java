package hexagon.interest.application.port.out;

public class OperationInterruptedException extends RuntimeException {
    public OperationInterruptedException(String message, Throwable cause) {
        super(message, cause);
    }
}
