package com.team23.eventticketing.user.repository;

import com.team23.eventticketing.user.model.UserStats;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserStatsRepository extends JpaRepository<UserStats, Long> {
}