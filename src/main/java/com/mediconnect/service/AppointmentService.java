package com.mediconnect.service;

import com.mediconnect.model.Appointment;
import com.mediconnect.model.AppointmentStatus;
import com.mediconnect.model.Doctor;
import com.mediconnect.repository.AppointmentRepository;
import com.mediconnect.repository.DoctorRepository;
import com.mediconnect.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class AppointmentService {

    public static final List<String> ACTIVE_SLOT_STATUSES = List.of(
            AppointmentStatus.PENDING_CONFIRMATION.name(),
            AppointmentStatus.CONFIRMED.name(),
            AppointmentStatus.RESCHEDULED.name(),
            AppointmentStatus.RESCHEDULE_REQUESTED.name(),
            "BOOKED"
    );

    private final AppointmentRepository repo;
    private final DoctorRepository doctorRepo;
    private final UserRepository userRepo;
    private final WhatsAppNotificationService notificationService;
    private final EmailNotificationService emailNotificationService;

    @Transactional
    public Appointment book(Appointment a) {
        if (a.getDoctorId() == null) {
            throw new IllegalArgumentException("Doctor selection is required");
        }
        Doctor doctor = doctorRepo.findById(a.getDoctorId())
                .orElseThrow(() -> new IllegalArgumentException("Selected doctor does not exist"));

        if (!doctor.isActive() || !doctor.isAvailable()) {
            throw new IllegalStateException("Selected doctor is currently unavailable");
        }
        if (a.getPatientId() == null || !userRepo.existsById(a.getPatientId())) {
            throw new IllegalArgumentException("Valid patientId is required");
        }
        validateDateAndTime(a.getDate(), a.getTime());

        if (repo.existsByDoctorIdAndDateAndTimeAndStatusIn(
                doctor.getId(), a.getDate(), a.getTime(), ACTIVE_SLOT_STATUSES)) {
            throw new IllegalStateException("Doctor already has an appointment for this slot");
        }

        if (a.getDoctor() == null || a.getDoctor().isBlank()) {
            a.setDoctor(doctor.getName());
        }
        if (a.getSpecialty() == null || a.getSpecialty().isBlank()) {
            a.setSpecialty(doctor.getSpecialization());
        }
        a.setStatus(AppointmentStatus.PENDING_CONFIRMATION.name());
        Appointment saved = repo.save(a);

        // Notifications run asynchronously and independently of DB transaction
        notificationService.sendAppointmentBooked(saved, doctor);
        notificationService.sendDoctorAppointmentRequest(saved, doctor);
        emailNotificationService.sendAppointmentBooked(saved, doctor);
        emailNotificationService.sendDoctorAppointmentRequest(saved, doctor);

        return saved;
    }

    public List<Appointment> all() {
        return repo.findAll();
    }

    public List<Appointment> byStatus(String status) {
        return repo.findByStatusOrderByDateAscTimeAsc(status);
    }

    public List<Appointment> byPatient(Long patientId) {
        return repo.findByPatientId(patientId);
    }

    public List<Appointment> byDoctor(Long doctorId) {
        return repo.findByDoctorId(doctorId);
    }

    @Transactional
    public Appointment confirm(Long id, Long actingUserId, boolean isAdmin) {
        Appointment appt = getOrThrow(id);
        String current = appt.getStatus();
        if (AppointmentStatus.CANCELLED.name().equalsIgnoreCase(current)
                || AppointmentStatus.REJECTED.name().equalsIgnoreCase(current)
                || AppointmentStatus.COMPLETED.name().equalsIgnoreCase(current)) {
            throw new IllegalStateException("Cannot confirm an appointment with status " + current);
        }

        Doctor doctor = resolveDoctor(appt);
        enforceDoctorOrAdmin(doctor, actingUserId, isAdmin);

        appt.setStatus(AppointmentStatus.CONFIRMED.name());
        appt.setConfirmedAt(Instant.now());
        Appointment saved = repo.save(appt);

        notificationService.sendAppointmentConfirmed(saved, doctor);
        emailNotificationService.sendAppointmentConfirmed(saved, doctor);
        if (isAdmin && doctor != null) {
            notificationService.sendDoctorConfirmationCopy(saved, doctor);
            emailNotificationService.sendDoctorConfirmationCopy(saved, doctor);
        }
        return saved;
    }

    @Transactional
    public Appointment reject(Long id, Long actingUserId, boolean isAdmin, String reason) {
        Appointment appt = getOrThrow(id);
        String current = appt.getStatus();
        if (AppointmentStatus.CANCELLED.name().equalsIgnoreCase(current)
                || AppointmentStatus.COMPLETED.name().equalsIgnoreCase(current)) {
            throw new IllegalStateException("Cannot reject an appointment with status " + current);
        }

        Doctor doctor = resolveDoctor(appt);
        enforceDoctorOrAdmin(doctor, actingUserId, isAdmin);

        appt.setStatus(AppointmentStatus.REJECTED.name());
        appt.setCancellationReason(reason != null && !reason.isBlank() ? reason : "Doctor unavailable / Appointment rejected");
        Appointment saved = repo.save(appt);

        notificationService.sendAppointmentRejected(saved, doctor, saved.getCancellationReason());
        emailNotificationService.sendAppointmentRejected(saved, doctor, saved.getCancellationReason());
        return saved;
    }

    @Transactional
    public Appointment cancel(Long id, String reason) {
        Appointment appt = getOrThrow(id);
        String current = appt.getStatus();
        if (AppointmentStatus.CANCELLED.name().equalsIgnoreCase(current)
                || AppointmentStatus.COMPLETED.name().equalsIgnoreCase(current)) {
            throw new IllegalStateException("Appointment is already " + current);
        }

        Doctor doctor = resolveDoctor(appt);
        appt.setStatus(AppointmentStatus.CANCELLED.name());
        appt.setCancellationReason(reason != null && !reason.isBlank() ? reason : "Cancelled");
        Appointment saved = repo.save(appt);

        notificationService.sendAppointmentCancelled(saved, doctor, saved.getCancellationReason());
        emailNotificationService.sendAppointmentCancelled(saved, doctor, saved.getCancellationReason());
        return saved;
    }

    @Transactional
    public Appointment reassignDoctor(Long id, Long newDoctorId) {
        Appointment appt = getOrThrow(id);
        Doctor newDoctor = doctorRepo.findById(newDoctorId)
                .orElseThrow(() -> new IllegalArgumentException("Doctor not found"));
        if (!newDoctor.isActive() || !newDoctor.isAvailable()) {
            throw new IllegalStateException("Assigned doctor is unavailable");
        }
        if (repo.existsByDoctorIdAndDateAndTimeAndStatusInAndIdNot(
                newDoctor.getId(), appt.getDate(), appt.getTime(), ACTIVE_SLOT_STATUSES, appt.getId())) {
            throw new IllegalStateException("Assigned doctor already has an appointment for this slot");
        }

        appt.setDoctorId(newDoctor.getId());
        appt.setDoctor(newDoctor.getName());
        appt.setSpecialty(newDoctor.getSpecialization());
        if (AppointmentStatus.REJECTED.name().equalsIgnoreCase(appt.getStatus())) {
            appt.setStatus(AppointmentStatus.PENDING_CONFIRMATION.name());
        }
        Appointment saved = repo.save(appt);
        notificationService.sendDoctorAppointmentRequest(saved, newDoctor);
        emailNotificationService.sendDoctorAppointmentRequest(saved, newDoctor);
        return saved;
    }

    @Transactional
    public Appointment requestReschedule(Long id, String newDate, String newTime, String reason) {
        Appointment appt = getOrThrow(id);
        String current = appt.getStatus();
        if (AppointmentStatus.CANCELLED.name().equalsIgnoreCase(current)
                || AppointmentStatus.REJECTED.name().equalsIgnoreCase(current)
                || AppointmentStatus.COMPLETED.name().equalsIgnoreCase(current)) {
            throw new IllegalStateException("Cannot reschedule an appointment with status " + current);
        }

        validateDateAndTime(newDate, newTime);
        Doctor doctor = resolveDoctor(appt);
        if (doctor == null || !doctor.isActive() || !doctor.isAvailable()) {
            throw new IllegalStateException("Doctor is currently unavailable for rescheduling");
        }
        if (repo.existsByDoctorIdAndDateAndTimeAndStatusInAndIdNot(
                doctor.getId(), newDate, newTime, ACTIVE_SLOT_STATUSES, appt.getId())) {
            throw new IllegalStateException("Requested slot is already booked for this doctor");
        }

        appt.setRequestedDate(newDate);
        appt.setRequestedTime(newTime);
        appt.setRescheduleReason(reason);
        appt.setStatus(AppointmentStatus.RESCHEDULE_REQUESTED.name());
        Appointment saved = repo.save(appt);

        notificationService.sendAppointmentRescheduleRequested(saved, doctor);
        emailNotificationService.sendAppointmentRescheduleRequested(saved, doctor);
        return saved;
    }

    @Transactional
    public Appointment approveReschedule(Long id, Long actingUserId, boolean isAdmin) {
        Appointment appt = getOrThrow(id);
        if (!AppointmentStatus.RESCHEDULE_REQUESTED.name().equalsIgnoreCase(appt.getStatus())) {
            throw new IllegalStateException("Appointment does not have a pending reschedule request");
        }
        Doctor doctor = resolveDoctor(appt);
        enforceDoctorOrAdmin(doctor, actingUserId, isAdmin);

        String newDate = appt.getRequestedDate();
        String newTime = appt.getRequestedTime();
        validateDateAndTime(newDate, newTime);

        if (doctor != null && repo.existsByDoctorIdAndDateAndTimeAndStatusInAndIdNot(
                doctor.getId(), newDate, newTime, ACTIVE_SLOT_STATUSES, appt.getId())) {
            throw new IllegalStateException("Requested slot is no longer available");
        }

        String oldDate = appt.getDate();
        String oldTime = appt.getTime();
        appt.setDate(newDate);
        appt.setTime(newTime);
        appt.setRequestedDate(null);
        appt.setRequestedTime(null);
        appt.setStatus(AppointmentStatus.RESCHEDULED.name());
        appt.setConfirmedAt(Instant.now());
        Appointment saved = repo.save(appt);

        notificationService.sendAppointmentRescheduled(saved, doctor, oldDate, oldTime);
        emailNotificationService.sendAppointmentRescheduled(saved, doctor, oldDate, oldTime);
        return saved;
    }

    @Transactional
    public Appointment updateStatus(Long id, String status, Long actingUserId, boolean isAdmin, String reason) {
        if (AppointmentStatus.CONFIRMED.name().equalsIgnoreCase(status)) {
            return confirm(id, actingUserId, isAdmin);
        }
        if (AppointmentStatus.REJECTED.name().equalsIgnoreCase(status)) {
            return reject(id, actingUserId, isAdmin, reason);
        }
        if (AppointmentStatus.CANCELLED.name().equalsIgnoreCase(status)) {
            return cancel(id, reason);
        }
        if (AppointmentStatus.COMPLETED.name().equalsIgnoreCase(status)) {
            Appointment appt = getOrThrow(id);
            if (!AppointmentStatus.CONFIRMED.name().equalsIgnoreCase(appt.getStatus())
                    && !AppointmentStatus.RESCHEDULED.name().equalsIgnoreCase(appt.getStatus())) {
                throw new IllegalStateException("Only confirmed appointments can be marked completed");
            }
            appt.setStatus(AppointmentStatus.COMPLETED.name());
            return repo.save(appt);
        }
        throw new IllegalArgumentException("Unsupported status: " + status);
    }

    private Appointment getOrThrow(Long id) {
        return repo.findById(id).orElseThrow(() -> new IllegalArgumentException("Appointment not found"));
    }

    private Doctor resolveDoctor(Appointment appt) {
        if (appt.getDoctorId() == null) return null;
        return doctorRepo.findById(appt.getDoctorId()).orElse(null);
    }

    private void enforceDoctorOrAdmin(Doctor doctor, Long actingUserId, boolean isAdmin) {
        if (isAdmin) return;
        if (doctor != null && doctor.getUserId() != null && actingUserId != null
                && !doctor.getUserId().equals(actingUserId)) {
            throw new SecurityException("Only the assigned doctor can confirm or reject this appointment");
        }
    }

    private void validateDateAndTime(String date, String time) {
        if (date == null || date.isBlank() || time == null || time.isBlank()) {
            throw new IllegalArgumentException("Appointment date and time are required");
        }
        try {
            LocalDate parsed = LocalDate.parse(date.trim());
            if (parsed.isBefore(LocalDate.now())) {
                throw new IllegalArgumentException("Appointment date cannot be in the past");
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid appointment date format (expected YYYY-MM-DD)");
        }
    }
}
