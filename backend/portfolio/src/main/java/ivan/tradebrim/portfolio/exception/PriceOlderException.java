package ivan.tradebrim.portfolio.exception;

public class PriceOlderException extends RuntimeException {
    public PriceOlderException(String message, Throwable cause) {
        super(message, cause);
    }

    public PriceOlderException(String message) {
        super(message);
    }
}
