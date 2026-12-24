package com.planner.auth;

import java.util.Optional;

import com.planner.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SocialIdentityRepository extends JpaRepository<SocialIdentity, Long> {
    @Query("select i.user from SocialIdentity i where i.provider = :provider and i.subject = :subject")
    Optional<User> findOwner(@Param("provider") String provider, @Param("subject") byte[] subject);

    boolean existsByUser_IdAndProvider(long userId, String provider);
}
