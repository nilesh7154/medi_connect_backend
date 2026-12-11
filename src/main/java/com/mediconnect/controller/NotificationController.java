package com.mediconnect.controller;

import com.mediconnect.model.Notification;
import com.mediconnect.repository.NotificationRepository;
import com.mediconnect.service.EmailNotificationService;
import com.mediconnect.service.WhatsAppNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationRepository notificationRepo;
    private final WhatsAppNotificationService notificationService;
    private final EmailNotificationService emailNotificationService;

    @GetMapping
    public List<Notification> all() {
        return notificationRepo.findAllByOrderByCreatedAtDesc();
    }

    @GetMapping("/appointment/{appointmentId}")
    public List<Notification> byAppointment(@PathVariable Long appointmentId) {
        return notificationRepo.findByAppointmentIdOrderByCreatedAtDesc(appointmentId);
    }

    @PostMapping("/{id}/retry")
    public ResponseEntity<?> retry(@PathVariable Long id) {
        Optional<Notification> opt = notificationRepo.findById(id);
        if (opt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        Notification n = opt.get();
        Notification updated = "EMAIL".equalsIgnoreCase(n.getChannel())
                ? emailNotificationService.dispatchNow(id, "Medi-Connect Notification")
                : notificationService.dispatchNow(id, null, null);
        return ResponseEntity.ok(updated);
    }

    @PostMapping("/twilio/status")
    public ResponseEntity<?> twilioStatusCallback(
            @RequestParam(value = "MessageSid", required = false) String messageSid,
            @RequestParam(value = "MessageStatus", required = false) String messageStatus,
            @RequestParam(value = "ErrorCode", required = false) String errorCode,
            @RequestParam(value = "ErrorMessage", required = false) String errorMessage) {
        notificationService.updateDeliveryStatus(messageSid, messageStatus, errorCode, errorMessage);
        return ResponseEntity.ok().build();
    }
}
