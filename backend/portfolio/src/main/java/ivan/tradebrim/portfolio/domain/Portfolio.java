package ivan.tradebrim.portfolio.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Entity
@Table(name="portfolios")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Portfolio {
    @Id
    @GeneratedValue(strategy=GenerationType.IDENTITY)
    @Getter
    private int id;

    @Getter
    @Column(nullable=false)
    private int userId;

    @Getter
    @Column(nullable=false)
    private BigDecimal cash;

    @Getter
    @Column(nullable=false)
    private BigDecimal reservedCash;

    @OneToMany(mappedBy = "portfolio")
    @Getter
    private List<Position> positions;
}

