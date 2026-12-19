package ivan.tradebrim.auth.exception.notfound;

import java.util.UUID;

public class UserIdNotFoundException extends UserNotFoundException {
    public UserIdNotFoundException(String message) {
        super(message);
    }

    public UserIdNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }

    public UserIdNotFoundException(UUID id) {
        super("User with id " + id + " not found");
    }
}
