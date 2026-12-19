package ivan.tradebrim.portfolio.exception;

public class PositionNotExistsException extends RuntimeException {
    public PositionNotExistsException(String message) {
        super(message);
    }
}
