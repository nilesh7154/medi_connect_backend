package com.mediconnect.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.mediconnect.model.Appointment;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    boolean existsByDoctorIdAndDateAndTime(Long doctorId, String date, String time);

    boolean existsByDoctorIdAndDateAndTimeAndStatusIn(
            Long doctorId, String date, String time, List<String> statuses);

    boolean existsByDoctorIdAndDateAndTimeAndStatusInAndIdNot(
            Long doctorId, String date, String time, List<String> statuses, Long id);

    List<Appointment> findByPatientId(Long patientId);

    List<Appointment> findByDoctorId(Long doctorId);

    List<Appointment> findByStatusOrderByDateAscTimeAsc(String status);
}
