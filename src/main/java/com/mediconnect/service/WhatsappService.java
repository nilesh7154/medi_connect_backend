package com.mediconnect.service;

import com.twilio.Twilio;
import com.twilio.rest.api.v2010.account.Message;
import com.twilio.type.PhoneNumber;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class WhatsappService {

    @Value("${twilio.account.sid:}")
    private String accountSid;

    @Value("${twilio.auth.token:}")
    private String authToken;

    @Value("${twilio.whatsapp.number:}")
    private String fromNumber;

    @Value("${twilio.content.sid:}")
    private String contentSid;

    private boolean twilioReady = false;

    @PostConstruct
    public void init() {
        if (accountSid != null && !accountSid.isBlank()
                && authToken != null && !authToken.isBlank()) {
            Twilio.init(accountSid, authToken);
            twilioReady = true;
            System.out.println("✅ Twilio initialized successfully.");
        } else {
            System.out.println("⚠️  Twilio credentials not configured – WhatsApp notifications disabled.");
        }
    }

    @Async
    public void send(String toPhone, String msg) {
        sendAppointmentConfirmation(toPhone, null, null, msg);
    }

    @Async
    public void sendAppointmentConfirmation(String toPhone, String date, String time, String fallbackMsg) {
        if (!twilioReady) {
            System.out.println("[WhatsApp MOCK] To: " + toPhone + " | Msg: " + fallbackMsg);
            return;
        }
        String cleaned = toPhone.replaceAll("[\\s\\-()]", "");
        String normalised = cleaned.startsWith("+") ? cleaned : "+91" + cleaned;
        String cleanFrom = fromNumber != null ? fromNumber.replaceFirst("^whatsapp:", "").trim() : "";
        try {
            Message message;
            if (contentSid != null && !contentSid.isBlank() && date != null && time != null) {
                String safeDate = date.replace("\"", "");
                String safeTime = time.replace("\"", "");
                String vars = "{\"1\":\"" + safeDate + "\",\"2\":\"" + safeTime + "\"}";
                message = Message.creator(
                        new PhoneNumber("whatsapp:" + normalised),
                        new PhoneNumber("whatsapp:" + cleanFrom),
                        (String) null
                )
                        .setContentSid(contentSid.trim())
                        .setContentVariables(vars)
                        .create();
            } else {
                message = Message.creator(
                        new PhoneNumber("whatsapp:" + normalised),
                        new PhoneNumber("whatsapp:" + cleanFrom),
                        fallbackMsg
                ).create();
            }
            System.out.println("✅ WhatsApp sent – SID: " + message.getSid());
        } catch (Exception e) {
            System.err.println("❌ WhatsApp send failed: " + e.getMessage());
        }
    }
}
