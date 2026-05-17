/*package com.team23.eventticketing.event.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import com.team23.eventticketing.event.model.UserRef;

@Repository
public interface UserRefRepository extends JpaRepository<UserRef, Long> {

    @Query(value = "SELECT role FROM users WHERE id = :id", nativeQuery = true)
    String findRoleById(@Param("id") Long id);
}
*/