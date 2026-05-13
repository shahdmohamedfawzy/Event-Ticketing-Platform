package com.team23.eventticketing.user.repository;

import com.team23.eventticketing.user.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmail(String email);

    boolean existsByPhone(String phone);

    Optional<User> findByEmail(String email);

    @Query(value = """
        SELECT * FROM users u
        WHERE 
        (CAST(:name AS text) IS NULL OR u.name ILIKE CONCAT('%', CAST(:name AS text), '%'))
        AND (CAST(:email AS text) IS NULL OR u.email ILIKE CONCAT('%', CAST(:email AS text), '%'))
        AND (CAST(:role AS text) IS NULL OR CAST(u.role AS text) = CAST(:role AS text))
        """, nativeQuery = true)
    List<User> searchUsers(
            @Param("name") String name,
            @Param("email") String email,
            @Param("role") String role
    );

    @Query(value = "SELECT * FROM users WHERE jsonb_extract_path_text(preferences, :key) = :value", nativeQuery = true)
    List<User> findUsersByPreference(
            @Param("key") String key,
            @Param("value") String value
    );

    @Query(value = """
        SELECT *
        FROM users
        WHERE preferences ->> 'favoriteCategory' = :category
        """, nativeQuery = true)
    List<User> findUsersByFavoriteCategory(@Param("category") String category);

    @Query("SELECT u FROM User u LEFT JOIN FETCH u.favoriteVenues WHERE u.id = :id")
    Optional<User> findWithFavoriteVenuesById(@Param("id") Long id);
}