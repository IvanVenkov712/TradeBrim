package ivan.tradebrim.auth.exception.notfound;

public class UserIdNotFoundException extends UserNotFoundException {
    public UserIdNotFoundException(String message) {
        super(message);
    }

    public UserIdNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }

    public UserIdNotFoundException(long id) {
        super("User with id " + id + " not found");
    }
}
