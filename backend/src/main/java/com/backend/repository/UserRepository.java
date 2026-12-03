package com.backend.repository;

import com.backend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface  UserRepository extends JpaRepository<User, Integer> {

    Optional<User> findByUsernameIgnoreCase(String name);

    List<User> findByUsernameContainingIgnoreCase(String title);

    List<User> findBySteamIdIn(java.util.Collection<String> steamIds);

}
