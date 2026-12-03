package com.backend.repository;

import com.backend.entity.SteamFriend;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SteamFriendRepository extends JpaRepository<SteamFriend, Integer> {

    List<SteamFriend> findByUser_Id(int userId);

    void deleteByUser_Id(int userId);

    Optional<SteamFriend> findByUser_IdAndSteamId(int userId, String steamId);

    @Query("select max(f.syncedAt) from SteamFriend f where f.user.id = :userId")
    Optional<Instant> findLastSyncedAt(@Param("userId") int userId);
}
