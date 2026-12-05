package ivan.tradebrim.auth.domain;

import ivan.tradebrim.auth.enums.UserRole;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.*;

@Entity
@Table(name="users")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Getter
    private int id;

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
}
