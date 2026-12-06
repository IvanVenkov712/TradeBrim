package ivan.tradebrim.auth.exception.notfound;

public class EmailNotFoundException extends UserNotFoundException {
    public EmailNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }

    public EmailNotFoundException(String email) {
        super("User with email " + email + " does not exist");
    }
}
