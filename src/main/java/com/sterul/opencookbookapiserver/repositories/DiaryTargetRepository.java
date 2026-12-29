package com.sterul.opencookbookapiserver.repositories;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.sterul.opencookbookapiserver.entities.diary.DiaryTarget;

public interface DiaryTargetRepository extends JpaRepository<DiaryTarget, Long> {

    Optional<DiaryTarget> findByUserIdAndValidFrom(Long userId, LocalDate validFrom);

    Optional<DiaryTarget> findFirstByUserIdAndValidFromLessThanEqualOrderByValidFromDesc(Long userId, LocalDate day);

    List<DiaryTarget> findAllByUserIdOrderByValidFrom(Long userId);

    void deleteAllByUserId(Long userId);
}
