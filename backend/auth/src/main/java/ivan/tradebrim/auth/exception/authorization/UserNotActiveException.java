package ivan.tradebrim.auth.exception.authorization;

public class UserNotActiveException extends UnauthorizedException {
    public UserNotActiveException(String message) {
        super(message);
    }

    public UserNotActiveException(String message, Throwable cause) {
        super(message, cause);
    }

    public UserNotActiveException() {
        super("User is not active.");
    }
}
