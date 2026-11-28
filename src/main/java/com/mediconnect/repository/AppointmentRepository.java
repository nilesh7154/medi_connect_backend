package com.mediconnect.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.mediconnect.model.Appointment;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

}