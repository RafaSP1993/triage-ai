package com.triageai.user;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<UserEntity, UUID> {

  Optional<UserEntity> findByEmail(String email);

  boolean existsByEmail(String email);

  boolean existsByRole(Role role);

  /**
   * Locks every ADMIN row until the transaction ends, so two role changes cannot both believe that
   * another ADMIN remains. The fixed order avoids deadlocks.
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select u from UserEntity u where u.role = com.triageai.user.Role.ADMIN order by u.id")
  List<UserEntity> findAdminsForUpdate();
}
