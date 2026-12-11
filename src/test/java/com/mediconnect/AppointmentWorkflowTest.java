package com.mediconnect;

import com.mediconnect.controller.UserController;
import com.mediconnect.dto.LoginRequest;
import com.mediconnect.model.Appointment;
import com.mediconnect.model.AppointmentStatus;
import com.mediconnect.model.Doctor;
import com.mediconnect.model.User;
import com.mediconnect.repository.AppointmentRepository;
import com.mediconnect.repository.DoctorRepository;
import com.mediconnect.repository.UserRepository;
import com.mediconnect.security.JwtUtil;
import com.mediconnect.service.AppointmentService;
import com.mediconnect.service.EmailNotificationService;
import com.mediconnect.service.UserService;
import com.mediconnect.service.WhatsAppNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppointmentWorkflowTest {

    @Mock private AppointmentRepository apptRepo;
    @Mock private DoctorRepository doctorRepo;
    @Mock private UserRepository userRepo;
    @Mock private UserService userService;
    @Mock private JwtUtil jwtUtil;
    @Mock private WhatsAppNotificationService notificationService;
    @Mock private EmailNotificationService emailNotificationService;

    private AppointmentService appointmentService;
    private UserController userController;

    private Doctor activeDoctor;
    private String futureDate;

    @BeforeEach
    void setUp() {
        appointmentService = new AppointmentService(apptRepo, doctorRepo, userRepo, notificationService, emailNotificationService);
        userController = new UserController();
        ReflectionTestUtils.setField(userController, "userService", userService);
        ReflectionTestUtils.setField(userController, "userRepository", userRepo);
        ReflectionTestUtils.setField(userController, "jwtUtil", jwtUtil);
        ReflectionTestUtils.setField(userController, "whatsAppNotificationService", notificationService);
        ReflectionTestUtils.setField(userController, "emailNotificationService", emailNotificationService);

        activeDoctor = new Doctor();
        activeDoctor.setId(1L);
        activeDoctor.setName("Dr. Sarah Johnson");
        activeDoctor.setSpecialization("Cardiology");
        activeDoctor.setPhone("+919876543210");
        activeDoctor.setUserId(100L);
        activeDoctor.setActive(true);
        activeDoctor.setAvailable(true);

        futureDate = LocalDate.now().plusDays(3).toString();
    }

    @Test
    void test1_newPatientRegistration_sendsWhatsAppMessage() {
        User u = new User();
        u.setName("Rahul");
        u.setEmail("rahul@test.com");
        u.setPassword("secret123");
        u.setPhone("8530019387");

        when(userRepo.findByEmail("rahul@test.com")).thenReturn(null);
        when(userService.registerUser(any(User.class))).thenAnswer(inv -> {
            User saved = inv.getArgument(0);
            saved.setId(10L);
            return saved;
        });
        when(jwtUtil.generateToken("rahul@test.com")).thenReturn("jwt-token");

        ResponseEntity<?> res = userController.registerUser(u);
        assertEquals(HttpStatus.CREATED, res.getStatusCode());
        verify(notificationService, times(1)).sendRegistrationSuccess(any(User.class));
    }

    @Test
    void test2_existingPatientLogin_doesNotSendRegistrationMessage() {
        User u = new User();
        u.setId(10L);
        u.setEmail("rahul@test.com");
        u.setPassword("secret123");
        u.setRole("PATIENT");

        when(userRepo.findByEmail("rahul@test.com")).thenReturn(u);
        when(jwtUtil.generateToken("rahul@test.com")).thenReturn("jwt-token");

        LoginRequest req = new LoginRequest();
        req.setEmail("rahul@test.com");
        req.setPassword("secret123");

        ResponseEntity<?> res = userController.loginUser(req);
        assertEquals(HttpStatus.OK, res.getStatusCode());
        verify(notificationService, never()).sendRegistrationSuccess(any());
    }

    @Test
    void test3And4_bookingValidAppointment_setsPendingAndNotifiesPatientAndDoctor() {
        when(doctorRepo.findById(1L)).thenReturn(Optional.of(activeDoctor));
        when(userRepo.existsById(10L)).thenReturn(true);
        when(apptRepo.existsByDoctorIdAndDateAndTimeAndStatusIn(eq(1L), eq(futureDate), eq("10:00 AM"), anyList()))
                .thenReturn(false);
        when(apptRepo.save(any(Appointment.class))).thenAnswer(inv -> {
            Appointment saved = inv.getArgument(0);
            saved.setId(50L);
            return saved;
        });

        Appointment req = new Appointment();
        req.setDoctorId(1L);
        req.setPatientId(10L);
        req.setPatientName("Rahul");
        req.setPatientPhone("8530019387");
        req.setDate(futureDate);
        req.setTime("10:00 AM");

        Appointment saved = appointmentService.book(req);
        assertEquals(AppointmentStatus.PENDING_CONFIRMATION.name(), saved.getStatus());
        verify(notificationService).sendAppointmentBooked(saved, activeDoctor);
        verify(notificationService).sendDoctorAppointmentRequest(saved, activeDoctor);
    }

    @Test
    void test5_doctorConfirms_updatesStatusAndNotifiesPatient() {
        Appointment appt = new Appointment();
        appt.setId(50L);
        appt.setDoctorId(1L);
        appt.setStatus(AppointmentStatus.PENDING_CONFIRMATION.name());

        when(apptRepo.findById(50L)).thenReturn(Optional.of(appt));
        when(doctorRepo.findById(1L)).thenReturn(Optional.of(activeDoctor));
        when(apptRepo.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        Appointment confirmed = appointmentService.confirm(50L, 100L, false);
        assertEquals(AppointmentStatus.CONFIRMED.name(), confirmed.getStatus());
        verify(notificationService).sendAppointmentConfirmed(confirmed, activeDoctor);
    }

    @Test
    void unauthorizedDoctorConfirm_throwsSecurityException() {
        Appointment appt = new Appointment();
        appt.setId(50L);
        appt.setDoctorId(1L);
        appt.setStatus(AppointmentStatus.PENDING_CONFIRMATION.name());

        when(apptRepo.findById(50L)).thenReturn(Optional.of(appt));
        when(doctorRepo.findById(1L)).thenReturn(Optional.of(activeDoctor));

        assertThrows(SecurityException.class, () -> appointmentService.confirm(50L, 999L, false));
    }

    @Test
    void test6_doctorRejects_notifiesPatientAndAdmin() {
        Appointment appt = new Appointment();
        appt.setId(50L);
        appt.setDoctorId(1L);
        appt.setStatus(AppointmentStatus.PENDING_CONFIRMATION.name());

        when(apptRepo.findById(50L)).thenReturn(Optional.of(appt));
        when(doctorRepo.findById(1L)).thenReturn(Optional.of(activeDoctor));
        when(apptRepo.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        Appointment rejected = appointmentService.reject(50L, 100L, false, "In surgery");
        assertEquals(AppointmentStatus.REJECTED.name(), rejected.getStatus());
        verify(notificationService).sendAppointmentRejected(rejected, activeDoctor, "In surgery");
    }

    @Test
    void test7_adminConfirms_notifiesPatientAndDoctor() {
        Appointment appt = new Appointment();
        appt.setId(50L);
        appt.setDoctorId(1L);
        appt.setStatus(AppointmentStatus.PENDING_CONFIRMATION.name());

        when(apptRepo.findById(50L)).thenReturn(Optional.of(appt));
        when(doctorRepo.findById(1L)).thenReturn(Optional.of(activeDoctor));
        when(apptRepo.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        Appointment confirmed = appointmentService.confirm(50L, 1L, true);
        assertEquals(AppointmentStatus.CONFIRMED.name(), confirmed.getStatus());
        verify(notificationService).sendAppointmentConfirmed(confirmed, activeDoctor);
        verify(notificationService).sendDoctorConfirmationCopy(confirmed, activeDoctor);
    }

    @Test
    void test8_adminCancels_savesReasonAndNotifiesPatientAndDoctor() {
        Appointment appt = new Appointment();
        appt.setId(50L);
        appt.setDoctorId(1L);
        appt.setStatus(AppointmentStatus.CONFIRMED.name());

        when(apptRepo.findById(50L)).thenReturn(Optional.of(appt));
        when(doctorRepo.findById(1L)).thenReturn(Optional.of(activeDoctor));
        when(apptRepo.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        Appointment cancelled = appointmentService.cancel(50L, "Clinic holiday");
        assertEquals(AppointmentStatus.CANCELLED.name(), cancelled.getStatus());
        assertEquals("Clinic holiday", cancelled.getCancellationReason());
        verify(notificationService).sendAppointmentCancelled(cancelled, activeDoctor, "Clinic holiday");
        assertThrows(IllegalStateException.class, () -> appointmentService.confirm(50L, 1L, true));
    }

    @Test
    void test9And10_rescheduleRequestAndApproval_updatesSlotAndNotifies() {
        String newDate = LocalDate.now().plusDays(5).toString();
        Appointment appt = new Appointment();
        appt.setId(50L);
        appt.setDoctorId(1L);
        appt.setDate(futureDate);
        appt.setTime("10:00 AM");
        appt.setStatus(AppointmentStatus.CONFIRMED.name());

        when(apptRepo.findById(50L)).thenReturn(Optional.of(appt));
        when(doctorRepo.findById(1L)).thenReturn(Optional.of(activeDoctor));
        when(apptRepo.existsByDoctorIdAndDateAndTimeAndStatusInAndIdNot(eq(1L), eq(newDate), eq("03:00 PM"), anyList(), eq(50L)))
                .thenReturn(false);
        when(apptRepo.save(any(Appointment.class))).thenAnswer(inv -> inv.getArgument(0));

        Appointment requested = appointmentService.requestReschedule(50L, newDate, "03:00 PM", "Work conflict");
        assertEquals(AppointmentStatus.RESCHEDULE_REQUESTED.name(), requested.getStatus());
        verify(notificationService).sendAppointmentRescheduleRequested(requested, activeDoctor);

        Appointment approved = appointmentService.approveReschedule(50L, 100L, false);
        assertEquals(AppointmentStatus.RESCHEDULED.name(), approved.getStatus());
        assertEquals(newDate, approved.getDate());
        assertEquals("03:00 PM", approved.getTime());
        verify(notificationService).sendAppointmentRescheduled(approved, activeDoctor, futureDate, "10:00 AM");
    }

    @Test
    void test11_bookingNonexistentDoctor_rejected() {
        when(doctorRepo.findById(999L)).thenReturn(Optional.empty());
        Appointment req = new Appointment();
        req.setDoctorId(999L);
        req.setPatientId(10L);
        req.setDate(futureDate);
        req.setTime("10:00 AM");

        assertThrows(IllegalArgumentException.class, () -> appointmentService.book(req));
    }

    @Test
    void test12_bookingUnavailableDoctor_rejected() {
        activeDoctor.setAvailable(false);
        when(doctorRepo.findById(1L)).thenReturn(Optional.of(activeDoctor));
        Appointment req = new Appointment();
        req.setDoctorId(1L);
        req.setPatientId(10L);
        req.setDate(futureDate);
        req.setTime("10:00 AM");

        assertThrows(IllegalStateException.class, () -> appointmentService.book(req));
    }

    @Test
    void test13_overlappingAppointment_rejected() {
        when(doctorRepo.findById(1L)).thenReturn(Optional.of(activeDoctor));
        when(userRepo.existsById(10L)).thenReturn(true);
        when(apptRepo.existsByDoctorIdAndDateAndTimeAndStatusIn(eq(1L), eq(futureDate), eq("10:00 AM"), anyList()))
                .thenReturn(true);

        Appointment req = new Appointment();
        req.setDoctorId(1L);
        req.setPatientId(10L);
        req.setDate(futureDate);
        req.setTime("10:00 AM");

        assertThrows(IllegalStateException.class, () -> appointmentService.book(req));
    }
}
