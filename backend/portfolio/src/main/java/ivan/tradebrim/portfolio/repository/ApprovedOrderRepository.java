package ivan.tradebrim.portfolio.repository;

import ivan.tradebrim.portfolio.domain.ApprovedOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ApprovedOrderRepository extends JpaRepository<ApprovedOrder, UUID> {

}
