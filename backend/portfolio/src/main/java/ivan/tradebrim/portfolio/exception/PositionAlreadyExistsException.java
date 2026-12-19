package ivan.tradebrim.portfolio.exception;

public class PositionAlreadyExistsException extends RuntimeException {
    public PositionAlreadyExistsException(String message) {
        super(message);
    }
}
