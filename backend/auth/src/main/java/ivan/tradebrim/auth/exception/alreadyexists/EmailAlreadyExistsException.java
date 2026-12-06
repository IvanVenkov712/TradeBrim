package ivan.tradebrim.auth.exception.alreadyexists;

public class EmailAlreadyExistsException extends UserAlreadyExistsException {
    public EmailAlreadyExistsException(String email) {
        super("User with email " + email + " already exists");
    }

    public EmailAlreadyExistsException(String message, Throwable cause) {
        super(message, cause);
    }
}
