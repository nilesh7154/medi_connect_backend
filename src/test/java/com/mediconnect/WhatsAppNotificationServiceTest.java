package com.mediconnect;

import com.mediconnect.model.Notification;
import com.mediconnect.model.User;
import com.mediconnect.repository.NotificationRepository;
import com.mediconnect.repository.UserRepository;
import com.mediconnect.service.WhatsAppNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WhatsAppNotificationServiceTest {

    @Mock
    private NotificationRepository notificationRepo;
    @Mock
    private UserRepository userRepo;

    private WhatsAppNotificationService service;

    @BeforeEach
    void setUp() {
        service = new WhatsAppNotificationService(notificationRepo, userRepo);
        lenient().when(notificationRepo.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            if (n.getId() == null) n.setId(1L);
            return n;
        });
    }

    @Test
    void formatE164_normalizesIndianAndInternationalNumbers() {
        assertEquals("+918530019387", service.formatE164("8530019387"));
        assertEquals("+918530019387", service.formatE164("+91 85300-19387"));
        assertEquals("+918530019387", service.formatE164("whatsapp:+918530019387"));
        assertNull(service.formatE164("123"));
        assertNull(service.formatE164(""));
    }

    @Test
    void invalidPhoneNumber_recordsFailedNotification() {
        when(notificationRepo.existsByEventKey("REG_USER_10")).thenReturn(false);

        User u = new User();
        u.setId(10L);
        u.setName("Test User");
        u.setPhone("bad-phone");

        service.sendRegistrationSuccess(u);

        ArgumentCaptor<Notification> cap = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepo).save(cap.capture());
        assertEquals("FAILED", cap.getValue().getStatus());
        assertEquals("INVALID_PHONE", cap.getValue().getErrorCode());
    }

    @Test
    void duplicateRegistrationEvent_isPrevented() {
        when(notificationRepo.existsByEventKey("REG_USER_5")).thenReturn(true);
        when(notificationRepo.findByEventKey("REG_USER_5")).thenReturn(Optional.of(new Notification()));

        User u = new User();
        u.setId(5L);
        u.setName("Rahul");
        u.setPhone("8530019387");

        service.sendRegistrationSuccess(u);

        verify(notificationRepo, never()).save(any());
    }

    @Test
    void missingTwilioCredentials_recordsActualFailureAndDoesNotThrow() {
        Notification pending = new Notification();
        pending.setId(77L);
        pending.setRecipientPhone("+918530019387");
        pending.setMessageBody("Hello");
        pending.setStatus("PENDING");

        when(notificationRepo.findById(77L)).thenReturn(Optional.of(pending));

        Notification result = service.dispatchNow(77L, null, null);
        assertNotNull(result);
        assertEquals("FAILED", result.getStatus());
        assertEquals("TWILIO_NOT_CONFIGURED", result.getErrorCode());
    }

    @Test
    void twilioStatusCallback_updatesDeliveryStatusAndError() {
        Notification existing = new Notification();
        existing.setId(12L);
        existing.setTwilioMessageSid("SM123");
        existing.setStatus("QUEUED");

        when(notificationRepo.findByTwilioMessageSid("SM123")).thenReturn(Optional.of(existing));

        Notification updated = service.updateDeliveryStatus("SM123", "delivered", null, null);
        assertEquals("DELIVERED", updated.getStatus());

        Notification failed = service.updateDeliveryStatus("SM123", "undelivered", "63016", "Outside 24h window");
        assertEquals("UNDELIVERED", failed.getStatus());
        assertEquals("63016", failed.getErrorCode());
    }
}
