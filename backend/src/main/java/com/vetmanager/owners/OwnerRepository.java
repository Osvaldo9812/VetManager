package com.vetmanager.owners;

import java.time.LocalDateTime;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface OwnerRepository extends JpaRepository<Owner, Long> {

    @Query("""
            select o from Owner o
            where (:term is null or concat(o.firstName, ' ', o.lastName) like :term escape '!'
                    or (:phone is not null and o.phone like :phone))
              and (:archived is null or (:archived = true and o.archivedAt is not null)
                    or (:archived = false and o.archivedAt is null))
              and (:start is null or o.registeredAt >= :start)
              and (:end is null or o.registeredAt < :end)
            """)
    Page<Owner> search(String term, String phone, Boolean archived, LocalDateTime start, LocalDateTime end,
                       Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Owner o where o.id = :id")
    Optional<Owner> lockById(long id);

    @Query("""
            select count(o) from Owner o where (:id is null or o.id <> :id)
              and ((o.firstName = :firstName and o.lastName = :lastName)
                   or (:phone is not null and o.phone = :phone)
                   or (:email is not null and o.email = :email))
            """)
    long countMatches(Long id, String firstName, String lastName, String phone, String email);
}
