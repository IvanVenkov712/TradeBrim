package ivan.tradebrim.portfolio.util;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

public class ConstraintValidationUtil {
    public static String getConstraintName(DataIntegrityViolationException ex) {
        Throwable cause = ex;

        while (cause != null) {
            if (cause instanceof ConstraintViolationException violation) {
                return violation.getConstraintName();
            }

            cause = cause.getCause();
        }

        return null;
    }
}

