package com.techdesk.user;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    List<User> findByActiveTrueAndRoleInOrderByFullNameAsc(Collection<Role> roles);

    long countByRoleAndActiveTrue(Role role);

    /**
     * True if tickets, comments, ticket history or assets refer to the user. Such users are
     * deactivated instead of deleted, so no historical data is lost. (The e-mail history keeps
     * the recipient address and only loses the link, see V5.)
     */
    @Query(value = """
            SELECT EXISTS (SELECT 1 FROM tickets WHERE requester_id = :userId OR assignee_id = :userId)
                OR EXISTS (SELECT 1 FROM ticket_comments WHERE author_id = :userId)
                OR EXISTS (SELECT 1 FROM ticket_activities WHERE actor_id = :userId)
                OR EXISTS (SELECT 1 FROM assets WHERE assigned_user_id = :userId)
            """, nativeQuery = true)
    boolean hasDependentRecords(@Param("userId") Long userId);
}
