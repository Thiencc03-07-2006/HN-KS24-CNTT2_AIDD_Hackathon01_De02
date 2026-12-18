package com.lenshub.repository;

import com.lenshub.model.Rental;
import com.lenshub.model.RentalStatus;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RentalRepository extends JpaRepository<Rental, Long> {
  List<Rental> findAllByOrderByIdAsc();

  List<Rental> findByDeviceIdAndStatusIn(Long deviceId, List<RentalStatus> statuses);

  List<Rental> findByStatusAndReturnedDateBetweenOrderByIdAsc(
      RentalStatus status, LocalDate from, LocalDate to);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT r FROM Rental r WHERE r.id = :id")
  Optional<Rental> findByIdForUpdate(@Param("id") Long id);
}
