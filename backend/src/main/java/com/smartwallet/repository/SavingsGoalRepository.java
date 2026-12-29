package com.smartwallet.repository;

import com.smartwallet.entity.SavingsGoal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SavingsGoalRepository extends JpaRepository<SavingsGoal, Long> {

    List<SavingsGoal> findAllByUserIdOrderByIdDesc(Long userId);
}
