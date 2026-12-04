package com.thebasket.inventory.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.thebasket.inventory.domain.Reservation;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {
}
