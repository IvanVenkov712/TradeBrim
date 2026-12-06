package ivan.tradebrim.auth.exception.alreadyexists;

public class UsernameAlreadyExistsException extends UserAlreadyExistsException {
    public UsernameAlreadyExistsException(String username) {
        super("Username " + username + " already exists");
    }

    public UsernameAlreadyExistsException(String message, Throwable cause) {
        super(message, cause);
    }
}
