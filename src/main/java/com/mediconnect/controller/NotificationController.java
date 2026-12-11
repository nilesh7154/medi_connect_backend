package com.mediconnect.controller;

import com.mediconnect.model.Notification;
import com.mediconnect.repository.NotificationRepository;
import com.mediconnect.service.WhatsAppNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationRepository notificationRepo;
    private final WhatsAppNotificationService notificationService;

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
        Notification updated = notificationService.dispatchNow(id, null, null);
        if (updated == null) {
            return ResponseEntity.notFound().build();
        }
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
