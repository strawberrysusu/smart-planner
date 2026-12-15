package com.planner.auth;

import java.util.Optional;

import com.planner.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GoogleIdentityRepository extends JpaRepository<GoogleIdentity, Long> {
    @Query("select g.user from GoogleIdentity g where g.subject = :subject")
    Optional<User> findOwner(@Param("subject") byte[] subject);

    boolean existsByUser_Id(long userId);
}
