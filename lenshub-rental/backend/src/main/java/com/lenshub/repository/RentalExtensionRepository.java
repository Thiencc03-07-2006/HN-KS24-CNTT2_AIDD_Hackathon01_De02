package com.lenshub.repository;

import com.lenshub.model.RentalExtension;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RentalExtensionRepository extends JpaRepository<RentalExtension, Long> {
  @Query("SELECT e FROM RentalExtension e WHERE e.rental.id = :rentalId ORDER BY e.id ASC")
  List<RentalExtension> findByRentalIdOrderByIdAsc(@Param("rentalId") Long rentalId);
}
