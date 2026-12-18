package com.foodnova.repo;

import com.foodnova.domain.DailySequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.Optional;

public interface DailySequenceRepository extends JpaRepository<DailySequence, DailySequence.Key> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DailySequence d where d.canteenId = :canteenId and d.seqDate = :date")
    Optional<DailySequence> lock(@Param("canteenId") Long canteenId, @Param("date") LocalDate date);
}
