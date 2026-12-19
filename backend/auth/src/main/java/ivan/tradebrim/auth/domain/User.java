package ivan.tradebrim.auth.domain;

import ivan.tradebrim.auth.enums.UserRole;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.*;

import java.util.UUID;

@Entity
@Table(name = "users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Getter
    private UUID id;

    @Getter
    @Column(unique = true, nullable = false)
    private String username;

    @Getter
    @Column(unique = true, nullable = false)
    private String email;

    @Getter
    @Column(nullable = false)
    private String fullName;

    @Getter
    @Column(nullable = false)
    private String passwordHash;

    @Getter
    @Column(nullable = false)
    private boolean active;

    @Enumerated(EnumType.STRING)
    @Getter
    private UserRole role;

    public User(String username,
                String email,
                String fullName,
                String passwordHash,
                boolean active,
                UserRole role
    ) {
        this.username = username;
        this.email = email;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.active = active;
        this.role = role;
    }

    public static User of(
        String username,
        String email,
        String fullName,
        String passwordHash
    ) {
        return new User(
            username,
            email,
            fullName,
            passwordHash,
            true,
            UserRole.TRADER
        );
    }
}
