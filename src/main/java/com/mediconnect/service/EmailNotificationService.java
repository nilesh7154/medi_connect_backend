package com.mediconnect.service;

import com.mediconnect.model.Appointment;
import com.mediconnect.model.Doctor;
import com.mediconnect.model.Notification;
import com.mediconnect.model.User;
import com.mediconnect.repository.NotificationRepository;
import com.mediconnect.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class EmailNotificationService {

    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final NotificationRepository notificationRepo;
    private final UserRepository userRepo;
    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${admin.email:}")
    private String adminEmail;

    @Value("${mail.from:}")
    private String mailFrom;

    @Value("${brevo.api.key:}")
    private String brevoApiKey;

    @Value("${resend.api.key:}")
    private String resendApiKey;

    @Value("${emailjs.service.id:}")
    private String emailJsServiceId;

    @Value("${emailjs.template.id:}")
    private String emailJsTemplateId;

    @Value("${emailjs.public.key:}")
    private String emailJsPublicKey;

    @Value("${emailjs.private.key:}")
    private String emailJsPrivateKey;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    public EmailNotificationService(
            NotificationRepository notificationRepo,
            UserRepository userRepo,
            @Autowired(required = false) JavaMailSender mailSender) {
        this.notificationRepo = notificationRepo;
        this.userRepo = userRepo;
        this.mailSender = mailSender;
    }

    public boolean isValidEmail(String email) {
        return email != null && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    public void sendRegistrationSuccess(User patient) {
        if (patient == null || patient.getId() == null) return;
        String eventKey = "EMAIL_REG_USER_" + patient.getId();
        String name = safe(patient.getName(), "Patient");
        String subject = "Welcome to Medi-Connect!";
        String body = "Hello " + name + ",\n\n"
                + "Welcome to Medi-Connect!\n\n"
                + "Your registration has been completed successfully.\n"
                + "You can now log in and book your doctor appointments.\n\n"
                + "Thank you for choosing Medi-Connect.";
        enqueueAndSend(eventKey, "EMAIL_REGISTRATION_SUCCESS", "PATIENT", patient.getEmail(),
                subject, body, null, patient.getId());
    }

    public void sendAppointmentBooked(Appointment appt, Doctor doctor) {
        String eventKey = "EMAIL_APPT_BOOKED_PAT_" + appt.getId();
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));
        String subject = "Medi-Connect: Appointment Request Submitted";
        String body = "Hello " + patientName + ",\n\n"
                + "Your appointment request has been successfully submitted!\n\n"
                + "Doctor: Dr. " + doctorName + "\n"
                + "Date: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\n"
                + "Status: Pending Confirmation\n\n"
                + "You will receive another notification once your appointment is confirmed.\n\n"
                + "Thank you,\nMedi-Connect";
        enqueueAndSend(eventKey, "EMAIL_APPOINTMENT_BOOKED", "PATIENT", appt.getEmail(),
                subject, body, appt.getId(), appt.getPatientId());
    }

    public void sendDoctorAppointmentRequest(Appointment appt, Doctor doctor) {
        if (doctor == null) return;
        String eventKey = "EMAIL_APPT_REQ_DOC_" + appt.getId() + "_" + doctor.getId();
        String doctorName = stripDrPrefix(safe(doctor.getName(), "Doctor"));
        String subject = "Medi-Connect: New Appointment Request";
        String body = "Hello Dr. " + doctorName + ",\n\n"
                + "You have received a new appointment request.\n\n"
                + "Patient: " + safe(appt.getPatientName(), "Patient") + "\n"
                + "Appointment Date: " + safe(appt.getDate(), "-") + "\n"
                + "Appointment Time: " + safe(appt.getTime(), "-") + "\n"
                + "Patient Contact: " + safe(appt.getPatientPhone(), "-") + "\n\n"
                + "Please log in to Medi-Connect to confirm or reject this appointment.\n\n"
                + "Thank you.";
        enqueueAndSend(eventKey, "EMAIL_DOCTOR_REQUEST", "DOCTOR", doctor.getEmail(),
                subject, body, appt.getId(), doctor.getUserId());
    }

    public void sendAppointmentConfirmed(Appointment appt, Doctor doctor) {
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));
        String subject = "Medi-Connect: Appointment CONFIRMED";
        String body = "Hello " + patientName + ",\n\n"
                + "Good news! Your appointment has been CONFIRMED.\n\n"
                + "Doctor: Dr. " + doctorName + "\n"
                + "Date: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\n\n"
                + "Please arrive on time.\n\nThank you,\nMedi-Connect.";
        enqueueAndSend("EMAIL_APPT_CONF_PAT_" + appt.getId() + "_" + ts, "EMAIL_APPOINTMENT_CONFIRMED",
                "PATIENT", appt.getEmail(), subject, body, appt.getId(), appt.getPatientId());
    }

    public void sendDoctorConfirmationCopy(Appointment appt, Doctor doctor) {
        if (doctor == null) return;
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String doctorName = stripDrPrefix(safe(doctor.getName(), "Doctor"));
        String subject = "Medi-Connect: Appointment Confirmed by Admin";
        String body = "Hello Dr. " + doctorName + ",\n\n"
                + "Appointment CONFIRMED by Admin.\n"
                + "Patient: " + safe(appt.getPatientName(), "Patient") + "\n"
                + "Date: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\n\nMedi-Connect.";
        enqueueAndSend("EMAIL_APPT_CONF_DOC_" + appt.getId() + "_" + ts, "EMAIL_APPOINTMENT_CONFIRMED",
                "DOCTOR", doctor.getEmail(), subject, body, appt.getId(), doctor.getUserId());
    }

    public void sendAppointmentRejected(Appointment appt, Doctor doctor, String reason) {
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));
        String subject = "Medi-Connect: Appointment Update (Doctor Unavailable)";
        String patientMsg = "Hello " + patientName + ",\n\n"
                + "Unfortunately, Dr. " + doctorName + " is unavailable for your requested appointment.\n\n"
                + "Date: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\n\n"
                + "Please log in to Medi-Connect to select another available appointment.\n\n"
                + "We apologize for the inconvenience.";
        enqueueAndSend("EMAIL_APPT_REJ_PAT_" + appt.getId() + "_" + ts, "EMAIL_APPOINTMENT_REJECTED",
                "PATIENT", appt.getEmail(), subject, patientMsg, appt.getId(), appt.getPatientId());

        String adminMsg = "Appointment requires administrative attention.\n\n"
                + "Patient: " + patientName + "\nDoctor: Dr. " + doctorName + "\n"
                + "Date: " + safe(appt.getDate(), "-") + "\nTime: " + safe(appt.getTime(), "-") + "\n"
                + "Reason: " + safe(reason, "Doctor unavailable / Appointment rejected.");
        sendAdminEmail("EMAIL_APPT_REJ_ADMIN_" + appt.getId() + "_" + ts, "EMAIL_ADMIN_ALERT",
                appt.getId(), "Medi-Connect Admin Alert: Appointment Rejected", adminMsg);
    }

    public void sendAppointmentCancelled(Appointment appt, Doctor doctor, String reason) {
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));
        String cancelReason = safe(reason, "Cancelled by administration");

        String patientMsg = "Hello " + patientName + ",\n\n"
                + "Your appointment has been cancelled.\n\n"
                + "Doctor: Dr. " + doctorName + "\nDate: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\nReason: " + cancelReason + "\n\n"
                + "Please visit Medi-Connect to book another appointment.\n\nThank you.";
        enqueueAndSend("EMAIL_APPT_CAN_PAT_" + appt.getId() + "_" + ts, "EMAIL_APPOINTMENT_CANCELLED",
                "PATIENT", appt.getEmail(), "Medi-Connect: Appointment Cancelled", patientMsg,
                appt.getId(), appt.getPatientId());

        if (doctor != null) {
            String docMsg = "Hello Dr. " + doctorName + ",\n\nAn appointment has been cancelled.\n"
                    + "Patient: " + patientName + "\nDate: " + safe(appt.getDate(), "-") + "\n"
                    + "Time: " + safe(appt.getTime(), "-") + "\nReason: " + cancelReason;
            enqueueAndSend("EMAIL_APPT_CAN_DOC_" + appt.getId() + "_" + ts, "EMAIL_APPOINTMENT_CANCELLED",
                    "DOCTOR", doctor.getEmail(), "Medi-Connect: Appointment Cancelled", docMsg,
                    appt.getId(), doctor.getUserId());
        }
    }

    public void sendAppointmentRescheduleRequested(Appointment appt, Doctor doctor) {
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));
        String msg = "Rescheduling Request\n\nPatient: " + safe(appt.getPatientName(), "Patient") + "\n"
                + "Doctor: Dr. " + doctorName + "\n"
                + "Current: " + safe(appt.getDate(), "-") + " at " + safe(appt.getTime(), "-") + "\n"
                + "Requested: " + safe(appt.getRequestedDate(), "-") + " at " + safe(appt.getRequestedTime(), "-");

        if (doctor != null) {
            enqueueAndSend("EMAIL_RESCHED_REQ_DOC_" + appt.getId() + "_" + ts, "EMAIL_RESCHEDULE_REQUESTED",
                    "DOCTOR", doctor.getEmail(), "Medi-Connect: Reschedule Request", msg,
                    appt.getId(), doctor.getUserId());
        }
        sendAdminEmail("EMAIL_RESCHED_REQ_ADMIN_" + appt.getId() + "_" + ts, "EMAIL_RESCHEDULE_REQUESTED",
                appt.getId(), "Medi-Connect: Reschedule Request", msg);
    }

    public void sendAppointmentRescheduled(Appointment appt, Doctor doctor, String oldDate, String oldTime) {
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));

        String patientMsg = "Hello " + patientName + ",\n\n"
                + "Your appointment has been successfully rescheduled.\n\n"
                + "Doctor: Dr. " + doctorName + "\n"
                + "Previous Date: " + safe(oldDate, "-") + "\nPrevious Time: " + safe(oldTime, "-") + "\n\n"
                + "New Date: " + safe(appt.getDate(), "-") + "\nNew Time: " + safe(appt.getTime(), "-") + "\n\n"
                + "Status: Confirmed\n\nThank you,\nMedi-Connect.";
        enqueueAndSend("EMAIL_RESCHED_PAT_" + appt.getId() + "_" + ts, "EMAIL_APPOINTMENT_RESCHEDULED",
                "PATIENT", appt.getEmail(), "Medi-Connect: Appointment Rescheduled", patientMsg,
                appt.getId(), appt.getPatientId());

        if (doctor != null) {
            String docMsg = "Hello Dr. " + doctorName + ",\n\nAppointment rescheduled & confirmed.\n"
                    + "Patient: " + patientName + "\nNew Date: " + safe(appt.getDate(), "-")
                    + "\nNew Time: " + safe(appt.getTime(), "-");
            enqueueAndSend("EMAIL_RESCHED_DOC_" + appt.getId() + "_" + ts, "EMAIL_APPOINTMENT_RESCHEDULED",
                    "DOCTOR", doctor.getEmail(), "Medi-Connect: Appointment Rescheduled", docMsg,
                    appt.getId(), doctor.getUserId());
        }
    }

    private void sendAdminEmail(String eventKey, String eventType, Long appointmentId, String subject, String body) {
        String target = adminEmail;
        if (target == null || target.isBlank()) {
            target = userRepo.findAll().stream()
                    .filter(u -> "ADMIN".equalsIgnoreCase(u.getRole()) && isValidEmail(u.getEmail()))
                    .map(User::getEmail)
                    .findFirst()
                    .orElse(null);
        }
        enqueueAndSend(eventKey, eventType, "ADMIN", target, subject, body, appointmentId, null);
    }

    public Notification enqueueAndSend(String eventKey, String eventType, String recipientRole,
                                       String toEmail, String subject, String body,
                                       Long appointmentId, Long userId) {
        if (notificationRepo.existsByEventKey(eventKey)) {
            return notificationRepo.findByEventKey(eventKey).orElse(null);
        }

        Notification n = new Notification();
        n.setEventKey(eventKey);
        n.setEventType(eventType);
        n.setChannel("EMAIL");
        n.setRecipientRole(recipientRole);
        n.setRecipientEmail(toEmail);
        n.setMessageBody(body);
        n.setAppointmentId(appointmentId);
        n.setUserId(userId);

        if (!isValidEmail(toEmail)) {
            n.setStatus("FAILED");
            n.setErrorCode("INVALID_EMAIL");
            n.setErrorMessage("Invalid or missing email address: " + toEmail);
            return notificationRepo.save(n);
        }

        n.setStatus("PENDING");
        Notification saved = notificationRepo.save(n);
        dispatchAsync(saved.getId(), subject);
        return saved;
    }

    @Async
    public void dispatchAsync(Long notificationId, String subject) {
        dispatchNow(notificationId, subject);
    }

    public Notification dispatchNow(Long notificationId, String subject) {
        Optional<Notification> opt = notificationRepo.findById(notificationId);
        if (opt.isEmpty()) return null;
        Notification n = opt.get();

        if (!isValidEmail(n.getRecipientEmail())) {
            n.setStatus("FAILED");
            n.setErrorCode("INVALID_EMAIL");
            n.setErrorMessage("Invalid email address: " + n.getRecipientEmail());
            return notificationRepo.save(n);
        }

        String effectiveSubject = subject != null ? subject : "Medi-Connect Notification";
        String senderEmail = (mailFrom != null && !mailFrom.isBlank())
                ? mailFrom.trim()
                : (mailUsername != null && !mailUsername.isBlank() ? mailUsername.trim() : "noreply@mediconnect.com");

        // 1. Prefer HTTPS APIs (EmailJS / Brevo / Resend) because Render free tier blocks outbound SMTP ports
        if (emailJsServiceId != null && !emailJsServiceId.isBlank()
                && emailJsTemplateId != null && !emailJsTemplateId.isBlank()
                && emailJsPublicKey != null && !emailJsPublicKey.isBlank()) {
            return sendViaEmailJs(n, effectiveSubject);
        }
        if (brevoApiKey != null && !brevoApiKey.isBlank()) {
            return sendViaBrevo(n, senderEmail, effectiveSubject);
        }
        if (resendApiKey != null && !resendApiKey.isBlank()) {
            return sendViaResend(n, senderEmail, effectiveSubject);
        }

        // 2. Fallback to SMTP JavaMailSender (works locally / VPS / paid hosts)
        if (mailSender == null || mailUsername == null || mailUsername.isBlank()
                || mailPassword == null || mailPassword.isBlank()) {
            n.setStatus("FAILED");
            n.setErrorCode("MAIL_NOT_CONFIGURED");
            n.setErrorMessage("Configure BREVO_API_KEY / RESEND_API_KEY (for Render) or MAIL_USERNAME/MAIL_PASSWORD (for SMTP).");
            return notificationRepo.save(n);
        }

        try {
            SimpleMailMessage msg = new SimpleMailMessage();
            msg.setFrom(mailUsername.trim());
            msg.setTo(n.getRecipientEmail().trim());
            msg.setSubject(effectiveSubject);
            msg.setText(n.getMessageBody());
            mailSender.send(msg);

            n.setStatus("SENT");
            n.setErrorCode(null);
            n.setErrorMessage(null);
            return notificationRepo.save(n);
        } catch (Exception ex) {
            n.setStatus("FAILED");
            n.setErrorCode("MAIL_SEND_FAILED");
            n.setErrorMessage(ex.getMessage());
            return notificationRepo.save(n);
        }
    }

    private Notification sendViaEmailJs(Notification n, String subject) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("{\"service_id\":\"").append(escapeJson(emailJsServiceId.trim())).append("\",")
              .append("\"template_id\":\"").append(escapeJson(emailJsTemplateId.trim())).append("\",")
              .append("\"user_id\":\"").append(escapeJson(emailJsPublicKey.trim())).append("\",");
            if (emailJsPrivateKey != null && !emailJsPrivateKey.isBlank()) {
                sb.append("\"accessToken\":\"").append(escapeJson(emailJsPrivateKey.trim())).append("\",");
            }
            sb.append("\"template_params\":{")
              .append("\"to_email\":\"").append(escapeJson(n.getRecipientEmail().trim())).append("\",")
              .append("\"email\":\"").append(escapeJson(n.getRecipientEmail().trim())).append("\",")
              .append("\"subject\":\"").append(escapeJson(subject)).append("\",")
              .append("\"message\":\"").append(escapeJson(n.getMessageBody())).append("\"}}");

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.emailjs.com/api/v1.0/email/send"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(sb.toString()))
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                n.setStatus("SENT");
                n.setErrorCode(null);
                n.setErrorMessage(null);
            } else {
                n.setStatus("FAILED");
                n.setErrorCode("EMAILJS_" + res.statusCode());
                n.setErrorMessage(res.body());
            }
        } catch (Exception ex) {
            n.setStatus("FAILED");
            n.setErrorCode("EMAILJS_ERROR");
            n.setErrorMessage(ex.getMessage());
        }
        return notificationRepo.save(n);
    }

    private Notification sendViaBrevo(Notification n, String senderEmail, String subject) {
        try {
            String json = "{\"sender\":{\"name\":\"Medi-Connect\",\"email\":\"" + escapeJson(senderEmail) + "\"},"
                    + "\"to\":[{\"email\":\"" + escapeJson(n.getRecipientEmail().trim()) + "\"}],"
                    + "\"subject\":\"" + escapeJson(subject) + "\","
                    + "\"textContent\":\"" + escapeJson(n.getMessageBody()) + "\"}";
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.brevo.com/v3/smtp/email"))
                    .timeout(Duration.ofSeconds(15))
                    .header("api-key", brevoApiKey.trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                n.setStatus("SENT");
                n.setErrorCode(null);
                n.setErrorMessage(null);
            } else {
                n.setStatus("FAILED");
                n.setErrorCode("BREVO_" + res.statusCode());
                n.setErrorMessage(res.body());
            }
        } catch (Exception ex) {
            n.setStatus("FAILED");
            n.setErrorCode("BREVO_ERROR");
            n.setErrorMessage(ex.getMessage());
        }
        return notificationRepo.save(n);
    }

    private Notification sendViaResend(Notification n, String senderEmail, String subject) {
        try {
            String json = "{\"from\":\"" + escapeJson(senderEmail) + "\","
                    + "\"to\":[\"" + escapeJson(n.getRecipientEmail().trim()) + "\"],"
                    + "\"subject\":\"" + escapeJson(subject) + "\","
                    + "\"text\":\"" + escapeJson(n.getMessageBody()) + "\"}";
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.resend.com/emails"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Authorization", "Bearer " + resendApiKey.trim())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> res = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                n.setStatus("SENT");
                n.setErrorCode(null);
                n.setErrorMessage(null);
            } else {
                n.setStatus("FAILED");
                n.setErrorCode("RESEND_" + res.statusCode());
                n.setErrorMessage(res.body());
            }
        } catch (Exception ex) {
            n.setStatus("FAILED");
            n.setErrorCode("RESEND_ERROR");
            n.setErrorMessage(ex.getMessage());
        }
        return notificationRepo.save(n);
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "")
                .replace("\n", "\\n");
    }

    private String safe(String val, String fallback) {
        return (val != null && !val.isBlank()) ? val : fallback;
    }

    private String stripDrPrefix(String name) {
        return name.replaceFirst("(?i)^dr\\.?\\s*", "").trim();
    }
}
