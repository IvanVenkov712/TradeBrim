package ivan.tradebrim.auth.exception.notfound;

public class UsernameNotFoundException extends UserNotFoundException {

    public UsernameNotFoundException(String message, Throwable cause) {
        super(message, cause);
    }

    public UsernameNotFoundException(String username) {
        super("Username " + username + " not found");
    }
}
