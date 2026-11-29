package com.mediconnect.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.mediconnect.model.Appointment;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    // Efficient slot-conflict check — hits index, never loads all rows
    boolean existsByDoctorIdAndDateAndTime(Long doctorId, String date, String time);

    // Fetch appointments for a specific patient
    List<Appointment> findByPatientId(Long patientId);

    // Fetch appointments for a specific doctor
    List<Appointment> findByDoctorId(Long doctorId);
}