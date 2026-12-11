package com.mediconnect.service;

import java.util.List;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

import com.mediconnect.model.Appointment;
import com.mediconnect.repository.AppointmentRepository;

@Service
@RequiredArgsConstructor
public class AppointmentService {

    private final AppointmentRepository repo;
    private final WhatsappService whatsappService;

    // Book appointment — uses indexed DB query instead of loading all rows
    public Appointment book(Appointment a) {

        // Fast: single indexed EXISTS query instead of findAll() loop
        if (a.getDoctorId() != null && repo.existsByDoctorIdAndDateAndTime(a.getDoctorId(), a.getDate(), a.getTime())) {
            throw new RuntimeException("Doctor already booked for this slot");
        }

        a.setStatus("BOOKED");
        Appointment saved = repo.save(a);

        // Send WhatsApp confirmation (runs async so it doesn't slow the response)
        try {
            if (saved.getPatientPhone() != null && !saved.getPatientPhone().isBlank()) {
                String msg = "✅ Your appointment is confirmed!\n"
                        + "📅 Date: " + saved.getDate()
                        + "\n⏰ Time: " + saved.getTime()
                        + "\n\nThank you for using MediConnect!";
                whatsappService.sendAppointmentConfirmation(
                        saved.getPatientPhone(),
                        saved.getDate(),
                        saved.getTime(),
                        msg
                );
            }
        } catch (Exception e) {
            // Don't fail the booking if WhatsApp send fails
            System.err.println("WhatsApp notification failed: " + e.getMessage());
        }

        return saved;
    }

    // Get all appointments
    public List<Appointment> all() {
        return repo.findAll();
    }

    // Get appointments by patient
    public List<Appointment> byPatient(Long patientId) {
        return repo.findByPatientId(patientId);
    }

    // Get appointments by doctor
    public List<Appointment> byDoctor(Long doctorId) {
        return repo.findByDoctorId(doctorId);
    }

    // Update appointment status
    public Appointment updateStatus(Long id, String status) {
        Appointment appt = repo.findById(id)
                .orElseThrow(() -> new RuntimeException("Appointment not found"));
        appt.setStatus(status);
        return repo.save(appt);
    }

    // Cancel / delete appointment
    public void cancel(Long id) {
        repo.deleteById(id);
    }
}