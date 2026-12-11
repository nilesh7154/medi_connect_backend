package com.mediconnect.repository;

import com.mediconnect.model.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    boolean existsByEventKey(String eventKey);
    Optional<Notification> findByEventKey(String eventKey);
    Optional<Notification> findByTwilioMessageSid(String twilioMessageSid);
    List<Notification> findByAppointmentIdOrderByCreatedAtDesc(Long appointmentId);
    List<Notification> findAllByOrderByCreatedAtDesc();
    List<Notification> findByStatusInAndRetryCountLessThanAndNextRetryAtBefore(
            List<String> statuses, int maxRetries, Instant now);
}
