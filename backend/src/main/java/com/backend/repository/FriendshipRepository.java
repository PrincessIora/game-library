package com.backend.repository;

import com.backend.entity.Friendship;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FriendshipRepository extends JpaRepository<Friendship, Integer> {

    /** The friendship or request between two users, in either direction. */
    @Query("""
            select f from Friendship f
            where (f.requester.id = :a and f.addressee.id = :b)
               or (f.requester.id = :b and f.addressee.id = :a)
            """)
    Optional<Friendship> findBetween(@Param("a") int userA, @Param("b") int userB);

    /** Every friendship and request (sent or received) involving a user. */
    @Query("""
            select f from Friendship f
            join fetch f.requester
            join fetch f.addressee
            where f.requester.id = :userId or f.addressee.id = :userId
            """)
    List<Friendship> findAllInvolving(@Param("userId") int userId);
}
