package com.mediconnect;

import com.mediconnect.model.Notification;
import com.mediconnect.model.User;
import com.mediconnect.repository.NotificationRepository;
import com.mediconnect.repository.UserRepository;
import com.mediconnect.service.EmailNotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailNotificationServiceTest {

    @Mock private NotificationRepository notificationRepo;
    @Mock private UserRepository userRepo;
    @Mock private JavaMailSender mailSender;

    private EmailNotificationService emailService;

    @BeforeEach
    void setUp() {
        emailService = new EmailNotificationService(notificationRepo, userRepo, mailSender);
        lenient().when(notificationRepo.save(any(Notification.class))).thenAnswer(inv -> {
            Notification n = inv.getArgument(0);
            if (n.getId() == null) n.setId(1L);
            return n;
        });
    }

    @Test
    void invalidEmail_recordsFailedNotification() {
        when(notificationRepo.existsByEventKey("EMAIL_REG_USER_1")).thenReturn(false);

        User u = new User();
        u.setId(1L);
        u.setName("Rahul");
        u.setEmail("not-an-email");

        emailService.sendRegistrationSuccess(u);

        ArgumentCaptor<Notification> cap = ArgumentCaptor.forClass(Notification.class);
        verify(notificationRepo).save(cap.capture());
        assertEquals("EMAIL", cap.getValue().getChannel());
        assertEquals("FAILED", cap.getValue().getStatus());
        assertEquals("INVALID_EMAIL", cap.getValue().getErrorCode());
    }

    @Test
    void configuredSmtp_sendsEmailAndMarksSent() {
        ReflectionTestUtils.setField(emailService, "mailUsername", "mediconnect@gmail.com");
        ReflectionTestUtils.setField(emailService, "mailPassword", "app-password");

        Notification pending = new Notification();
        pending.setId(22L);
        pending.setChannel("EMAIL");
        pending.setRecipientEmail("patient@example.com");
        pending.setMessageBody("Appointment confirmed");
        pending.setStatus("PENDING");

        when(notificationRepo.findById(22L)).thenReturn(Optional.of(pending));

        Notification res = emailService.dispatchNow(22L, "Medi-Connect: Confirmed");
        assertEquals("SENT", res.getStatus());
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void unconfiguredSmtp_recordsMailNotConfiguredWithoutThrowing() {
        Notification pending = new Notification();
        pending.setId(23L);
        pending.setChannel("EMAIL");
        pending.setRecipientEmail("patient@example.com");
        pending.setMessageBody("Hello");
        pending.setStatus("PENDING");

        when(notificationRepo.findById(23L)).thenReturn(Optional.of(pending));

        Notification res = emailService.dispatchNow(23L, "Welcome");
        assertEquals("FAILED", res.getStatus());
        assertEquals("MAIL_NOT_CONFIGURED", res.getErrorCode());
    }
}
