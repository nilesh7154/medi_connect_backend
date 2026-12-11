package com.mediconnect.service;

import com.mediconnect.model.Appointment;
import com.mediconnect.model.Doctor;
import com.mediconnect.model.Notification;
import com.mediconnect.model.User;
import com.mediconnect.repository.NotificationRepository;
import com.mediconnect.repository.UserRepository;
import com.twilio.Twilio;
import com.twilio.exception.ApiException;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.rest.api.v2010.account.MessageCreator;
import com.twilio.type.PhoneNumber;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class WhatsAppNotificationService {

    private static final Pattern E164_PATTERN = Pattern.compile("^\\+[1-9]\\d{9,14}$");
    private static final int MAX_RETRIES = 3;

    private final NotificationRepository notificationRepo;
    private final UserRepository userRepo;

    @Value("${twilio.account.sid:}")
    private String accountSid;

    @Value("${twilio.auth.token:}")
    private String authToken;

    @Value("${twilio.whatsapp.number:}")
    private String fromNumber;

    @Value("${twilio.content.sid:}")
    private String contentSid;

    @Value("${twilio.status.callback.url:}")
    private String statusCallbackUrl;

    @Value("${admin.whatsapp.number:}")
    private String adminWhatsappNumber;

    private boolean twilioReady = false;

    public WhatsAppNotificationService(NotificationRepository notificationRepo, UserRepository userRepo) {
        this.notificationRepo = notificationRepo;
        this.userRepo = userRepo;
    }

    @PostConstruct
    public void init() {
        if (accountSid != null && !accountSid.isBlank()
                && authToken != null && !authToken.isBlank()
                && fromNumber != null && !fromNumber.isBlank()) {
            Twilio.init(accountSid.trim(), authToken.trim());
            twilioReady = true;
            System.out.println("Twilio WhatsApp initialized.");
        } else {
            twilioReady = false;
            System.out.println("Twilio credentials not fully configured - WhatsApp delivery will be recorded as FAILED.");
        }
    }

    public String formatE164(String rawPhone) {
        if (rawPhone == null || rawPhone.isBlank()) {
            return null;
        }
        String cleaned = rawPhone.replaceFirst("^whatsapp:", "").replaceAll("[\\s\\-()]", "");
        if (!cleaned.startsWith("+")) {
            if (cleaned.matches("^\\d{10}$")) {
                cleaned = "+91" + cleaned;
            } else if (cleaned.matches("^91\\d{10}$")) {
                cleaned = "+" + cleaned;
            }
        }
        return E164_PATTERN.matcher(cleaned).matches() ? cleaned : null;
    }

    public void sendRegistrationSuccess(User patient) {
        if (patient == null || patient.getId() == null) return;
        String eventKey = "REG_USER_" + patient.getId();
        String name = safe(patient.getName(), "Patient");
        String body = "Hello " + name + ",\n\n"
                + "Welcome to Medi-Connect!\n\n"
                + "Your registration has been completed successfully.\n\n"
                + "You can now log in and book your doctor appointments.\n\n"
                + "Thank you for choosing Medi-Connect.";
        enqueueAndSend(eventKey, "REGISTRATION_SUCCESS", "PATIENT", patient.getPhone(),
                body, null, patient.getId(), null, null);
    }

    public void sendAppointmentBooked(Appointment appt, Doctor doctor) {
        String eventKey = "APPT_BOOKED_PATIENT_" + appt.getId();
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? safe(doctor.getName(), "Doctor") : safe(appt.getDoctor(), "Doctor");
        String body = "Hello " + patientName + ",\n\n"
                + "Your appointment request has been successfully submitted!\n\n"
                + "Doctor: Dr. " + stripDrPrefix(doctorName) + "\n"
                + "Date: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\n"
                + "Status: Pending Confirmation\n\n"
                + "You will receive another notification once your appointment is confirmed.\n\n"
                + "Thank you,\nMedi-Connect";
        enqueueAndSend(eventKey, "APPOINTMENT_BOOKED", "PATIENT", appt.getPatientPhone(),
                body, appt.getId(), appt.getPatientId(), appt.getDate(), appt.getTime());
    }

    public void sendDoctorAppointmentRequest(Appointment appt, Doctor doctor) {
        if (doctor == null) return;
        String eventKey = "APPT_REQ_DOC_" + appt.getId() + "_" + doctor.getId();
        String doctorName = stripDrPrefix(safe(doctor.getName(), "Doctor"));
        String patientName = safe(appt.getPatientName(), "Patient");
        String body = "Hello Dr. " + doctorName + ",\n\n"
                + "You have received a new appointment request.\n\n"
                + "Patient: " + patientName + "\n"
                + "Appointment Date: " + safe(appt.getDate(), "-") + "\n"
                + "Appointment Time: " + safe(appt.getTime(), "-") + "\n"
                + "Patient Contact: " + safe(appt.getPatientPhone(), "-") + "\n\n"
                + "Please log in to Medi-Connect to confirm or reject this appointment.\n\n"
                + "Thank you.";
        enqueueAndSend(eventKey, "DOCTOR_REQUEST", "DOCTOR", doctor.getPhone(),
                body, appt.getId(), doctor.getUserId(), appt.getDate(), appt.getTime());
    }

    public void sendAppointmentConfirmed(Appointment appt, Doctor doctor) {
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String eventKey = "APPT_CONFIRMED_PAT_" + appt.getId() + "_" + ts;
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));
        String body = "Hello " + patientName + ",\n\n"
                + "Good news! Your appointment has been CONFIRMED.\n\n"
                + "Doctor: Dr. " + doctorName + "\n"
                + "Date: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\n\n"
                + "Please arrive on time.\n\n"
                + "Thank you,\nMedi-Connect.";
        enqueueAndSend(eventKey, "APPOINTMENT_CONFIRMED", "PATIENT", appt.getPatientPhone(),
                body, appt.getId(), appt.getPatientId(), appt.getDate(), appt.getTime());
    }

    public void sendDoctorConfirmationCopy(Appointment appt, Doctor doctor) {
        if (doctor == null) return;
        String eventKey = "APPT_CONFIRMED_DOC_" + appt.getId() + "_" + Instant.now().toEpochMilli();
        String doctorName = stripDrPrefix(safe(doctor.getName(), "Doctor"));
        String body = "Hello Dr. " + doctorName + ",\n\n"
                + "Appointment CONFIRMED by Admin.\n"
                + "Patient: " + safe(appt.getPatientName(), "Patient") + "\n"
                + "Date: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\n\nMedi-Connect.";
        enqueueAndSend(eventKey, "APPOINTMENT_CONFIRMED", "DOCTOR", doctor.getPhone(),
                body, appt.getId(), doctor.getUserId(), appt.getDate(), appt.getTime());
    }

    public void sendAppointmentRejected(Appointment appt, Doctor doctor, String reason) {
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));

        String patientMsg = "Hello " + patientName + ",\n\n"
                + "Unfortunately, Dr. " + doctorName + " is unavailable for your requested appointment.\n\n"
                + "Date: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\n\n"
                + "Please log in to Medi-Connect to select another available appointment or contact the administration.\n\n"
                + "We apologize for the inconvenience.";
        enqueueAndSend("APPT_REJ_PAT_" + appt.getId() + "_" + ts, "APPOINTMENT_REJECTED", "PATIENT",
                appt.getPatientPhone(), patientMsg, appt.getId(), appt.getPatientId(), null, null);

        String adminMsg = "Appointment requires administrative attention.\n\n"
                + "Patient: " + patientName + "\n"
                + "Doctor: Dr. " + doctorName + "\n"
                + "Date: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\n"
                + "Reason: " + safe(reason, "Doctor unavailable / Appointment rejected.") + "\n\n"
                + "Please review and take appropriate action.";
        sendAdminNotification("APPT_REJ_ADMIN_" + appt.getId() + "_" + ts, "ADMIN_ALERT", appt.getId(), adminMsg);
    }

    public void sendAppointmentCancelled(Appointment appt, Doctor doctor, String reason) {
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));
        String cancelReason = safe(reason, "Cancelled by administration");

        String patientMsg = "Hello " + patientName + ",\n\n"
                + "Your appointment has been cancelled.\n\n"
                + "Doctor: Dr. " + doctorName + "\n"
                + "Date: " + safe(appt.getDate(), "-") + "\n"
                + "Time: " + safe(appt.getTime(), "-") + "\n"
                + "Reason: " + cancelReason + "\n\n"
                + "Please visit Medi-Connect to book another appointment.\n\n"
                + "Thank you.";
        enqueueAndSend("APPT_CANCEL_PAT_" + appt.getId() + "_" + ts, "APPOINTMENT_CANCELLED", "PATIENT",
                appt.getPatientPhone(), patientMsg, appt.getId(), appt.getPatientId(), null, null);

        if (doctor != null) {
            String docMsg = "Hello Dr. " + doctorName + ",\n\n"
                    + "An appointment has been cancelled.\n"
                    + "Patient: " + patientName + "\n"
                    + "Date: " + safe(appt.getDate(), "-") + "\n"
                    + "Time: " + safe(appt.getTime(), "-") + "\n"
                    + "Reason: " + cancelReason;
            enqueueAndSend("APPT_CANCEL_DOC_" + appt.getId() + "_" + ts, "APPOINTMENT_CANCELLED", "DOCTOR",
                    doctor.getPhone(), docMsg, appt.getId(), doctor.getUserId(), null, null);
        }
    }

    public void sendAppointmentRescheduleRequested(Appointment appt, Doctor doctor) {
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));

        String msg = "Rescheduling Request\n\n"
                + "Patient: " + patientName + "\n"
                + "Doctor: Dr. " + doctorName + "\n"
                + "Current: " + safe(appt.getDate(), "-") + " at " + safe(appt.getTime(), "-") + "\n"
                + "Requested: " + safe(appt.getRequestedDate(), "-") + " at " + safe(appt.getRequestedTime(), "-");

        if (doctor != null) {
            enqueueAndSend("APPT_RESCHED_REQ_DOC_" + appt.getId() + "_" + ts, "APPOINTMENT_RESCHEDULE_REQUESTED",
                    "DOCTOR", doctor.getPhone(), msg, appt.getId(), doctor.getUserId(), null, null);
        }
        sendAdminNotification("APPT_RESCHED_REQ_ADMIN_" + appt.getId() + "_" + ts,
                "APPOINTMENT_RESCHEDULE_REQUESTED", appt.getId(), msg);
    }

    public void sendAppointmentRescheduled(Appointment appt, Doctor doctor, String oldDate, String oldTime) {
        String ts = String.valueOf(Instant.now().toEpochMilli());
        String patientName = safe(appt.getPatientName(), "Patient");
        String doctorName = doctor != null ? stripDrPrefix(safe(doctor.getName(), "Doctor")) : stripDrPrefix(safe(appt.getDoctor(), "Doctor"));

        String patientMsg = "Hello " + patientName + ",\n\n"
                + "Your appointment has been successfully rescheduled.\n\n"
                + "Doctor: Dr. " + doctorName + "\n"
                + "Previous Date: " + safe(oldDate, "-") + "\n"
                + "Previous Time: " + safe(oldTime, "-") + "\n\n"
                + "New Date: " + safe(appt.getDate(), "-") + "\n"
                + "New Time: " + safe(appt.getTime(), "-") + "\n\n"
                + "Status: Confirmed\n\n"
                + "Thank you,\nMedi-Connect.";
        enqueueAndSend("APPT_RESCHED_PAT_" + appt.getId() + "_" + ts, "APPOINTMENT_RESCHEDULED", "PATIENT",
                appt.getPatientPhone(), patientMsg, appt.getId(), appt.getPatientId(), appt.getDate(), appt.getTime());

        if (doctor != null) {
            String docMsg = "Hello Dr. " + doctorName + ",\n\n"
                    + "Appointment rescheduled & confirmed.\n"
                    + "Patient: " + patientName + "\n"
                    + "New Date: " + safe(appt.getDate(), "-") + "\n"
                    + "New Time: " + safe(appt.getTime(), "-");
            enqueueAndSend("APPT_RESCHED_DOC_" + appt.getId() + "_" + ts, "APPOINTMENT_RESCHEDULED", "DOCTOR",
                    doctor.getPhone(), docMsg, appt.getId(), doctor.getUserId(), appt.getDate(), appt.getTime());
        }
    }

    public void sendAdminNotification(String eventKey, String eventType, Long appointmentId, String message) {
        String adminPhone = adminWhatsappNumber;
        if (adminPhone == null || adminPhone.isBlank()) {
            adminPhone = userRepo.findAll().stream()
                    .filter(u -> "ADMIN".equalsIgnoreCase(u.getRole()) && u.getPhone() != null && !u.getPhone().isBlank())
                    .map(User::getPhone)
                    .findFirst()
                    .orElse(null);
        }
        enqueueAndSend(eventKey, eventType, "ADMIN", adminPhone, message, appointmentId, null, null, null);
    }

    public Notification enqueueAndSend(String eventKey, String eventType, String recipientRole,
                                       String rawPhone, String body, Long appointmentId, Long userId,
                                       String templateDate, String templateTime) {
        if (notificationRepo.existsByEventKey(eventKey)) {
            return notificationRepo.findByEventKey(eventKey).orElse(null);
        }

        String formatted = formatE164(rawPhone);
        Notification n = new Notification();
        n.setEventKey(eventKey);
        n.setEventType(eventType);
        n.setChannel("WHATSAPP");
        n.setRecipientRole(recipientRole);
        n.setRecipientPhone(formatted != null ? formatted : rawPhone);
        n.setMessageBody(body);
        n.setAppointmentId(appointmentId);
        n.setUserId(userId);

        if (formatted == null) {
            n.setStatus("FAILED");
            n.setErrorCode("INVALID_PHONE");
            n.setErrorMessage("Invalid or missing WhatsApp phone number: " + rawPhone);
            return notificationRepo.save(n);
        }

        n.setStatus("PENDING");
        n.setNextRetryAt(Instant.now());
        Notification saved = notificationRepo.save(n);
        dispatchAsync(saved.getId(), templateDate, templateTime);
        return saved;
    }

    @Async
    public void dispatchAsync(Long notificationId, String templateDate, String templateTime) {
        dispatchNow(notificationId, templateDate, templateTime);
    }

    public Notification dispatchNow(Long notificationId, String templateDate, String templateTime) {
        Optional<Notification> opt = notificationRepo.findById(notificationId);
        if (opt.isEmpty()) return null;
        Notification n = opt.get();

        if (!twilioReady) {
            n.setStatus("FAILED");
            n.setErrorCode("TWILIO_NOT_CONFIGURED");
            n.setErrorMessage("Twilio credentials (TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN, TWILIO_WHATSAPP_NUMBER) are not configured.");
            return notificationRepo.save(n);
        }

        String formatted = formatE164(n.getRecipientPhone());
        if (formatted == null) {
            n.setStatus("FAILED");
            n.setErrorCode("INVALID_PHONE");
            n.setErrorMessage("Invalid E.164 phone number: " + n.getRecipientPhone());
            return notificationRepo.save(n);
        }

        String cleanFrom = fromNumber.replaceFirst("^whatsapp:", "").trim();
        try {
            MessageCreator creator;
            if (contentSid != null && !contentSid.isBlank() && templateDate != null && templateTime != null) {
                String vars = "{\"1\":\"" + templateDate.replace("\"", "") + "\",\"2\":\"" + templateTime.replace("\"", "") + "\"}";
                creator = Message.creator(
                        new PhoneNumber("whatsapp:" + formatted),
                        new PhoneNumber("whatsapp:" + cleanFrom),
                        (String) null
                ).setContentSid(contentSid.trim()).setContentVariables(vars);
            } else {
                creator = Message.creator(
                        new PhoneNumber("whatsapp:" + formatted),
                        new PhoneNumber("whatsapp:" + cleanFrom),
                        n.getMessageBody()
                );
            }

            if (statusCallbackUrl != null && !statusCallbackUrl.isBlank()) {
                creator.setStatusCallback(URI.create(statusCallbackUrl.trim()));
            }

            Message msg = creator.create();
            n.setTwilioMessageSid(msg.getSid());
            String statusStr = msg.getStatus() != null ? msg.getStatus().toString().toUpperCase() : "QUEUED";
            n.setStatus(statusStr);
            n.setErrorCode(msg.getErrorCode() != null ? String.valueOf(msg.getErrorCode()) : null);
            n.setErrorMessage(msg.getErrorMessage());
            n.setNextRetryAt(null);
            return notificationRepo.save(n);
        } catch (ApiException ex) {
            n.setStatus("FAILED");
            n.setErrorCode(String.valueOf(ex.getCode()));
            n.setErrorMessage(ex.getMessage());
            // Retry transient 5xx/rate-limit Twilio errors; do not auto-retry permanent 4xx errors like invalid number
            if (ex.getStatusCode() >= 500 || ex.getStatusCode() == 429) {
                scheduleRetry(n);
            } else {
                n.setNextRetryAt(null);
            }
            return notificationRepo.save(n);
        } catch (Exception ex) {
            n.setStatus("FAILED");
            n.setErrorCode("TWILIO_UNAVAILABLE");
            n.setErrorMessage(ex.getMessage());
            scheduleRetry(n);
            return notificationRepo.save(n);
        }
    }

    private void scheduleRetry(Notification n) {
        int nextCount = n.getRetryCount() + 1;
        n.setRetryCount(nextCount);
        if (nextCount < MAX_RETRIES) {
            n.setNextRetryAt(Instant.now().plusSeconds(30L * nextCount));
        } else {
            n.setNextRetryAt(null);
        }
    }

    @Scheduled(fixedDelay = 60000)
    @Transactional
    public void processRetries() {
        List<Notification> pending = notificationRepo
                .findByStatusInAndRetryCountLessThanAndNextRetryAtBefore(
                        List.of("PENDING", "FAILED"), MAX_RETRIES, Instant.now());
        for (Notification n : pending) {
            if (n.getNextRetryAt() != null) {
                dispatchNow(n.getId(), null, null);
            }
        }
    }

    public Notification updateDeliveryStatus(String messageSid, String twilioStatus, String errorCode, String errorMessage) {
        if (messageSid == null || messageSid.isBlank()) return null;
        Optional<Notification> opt = notificationRepo.findByTwilioMessageSid(messageSid);
        if (opt.isEmpty()) return null;
        Notification n = opt.get();
        if (twilioStatus != null && !twilioStatus.isBlank()) {
            n.setStatus(twilioStatus.trim().toUpperCase());
        }
        if (errorCode != null && !errorCode.isBlank()) {
            n.setErrorCode(errorCode);
        }
        if (errorMessage != null && !errorMessage.isBlank()) {
            n.setErrorMessage(errorMessage);
        }
        return notificationRepo.save(n);
    }

    private String safe(String val, String fallback) {
        return (val != null && !val.isBlank()) ? val : fallback;
    }

    private String stripDrPrefix(String name) {
        return name.replaceFirst("(?i)^dr\\.?\\s*", "").trim();
    }
}
