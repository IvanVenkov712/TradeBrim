package ivan.tradebrim.portfolio.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigInteger;

@Entity
@Table(name="positions")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Position {
    @Id
    @GeneratedValue(strategy= GenerationType.IDENTITY)
    @Getter
    private int id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "portfolio_id", nullable = false)
    @Getter
    private Portfolio portfolio;

    @Column(nullable = false)
    @Getter
    private String asset;

    @Column(nullable = false)
    @Getter
    private BigInteger amount;

    @Column(nullable = false)
    @Getter
    private BigInteger reservedAmount;
}
