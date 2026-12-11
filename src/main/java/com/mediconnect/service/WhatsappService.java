package com.mediconnect.service;

import org.springframework.stereotype.Service;

@Service
public class WhatsappService {
    private final WhatsAppNotificationService notificationService;

    public WhatsappService(WhatsAppNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    public void send(String toPhone, String msg) {
        notificationService.enqueueAndSend(
                "GENERIC_" + System.currentTimeMillis(),
                "GENERAL",
                "PATIENT",
                toPhone,
                msg,
                null,
                null,
                null,
                null
        );
    }
}
