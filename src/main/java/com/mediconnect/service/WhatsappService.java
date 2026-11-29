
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

    /**
     * Send a WhatsApp message via Twilio.
     * Runs asynchronously so it never blocks the HTTP response.
     *
     * @param toPhone recipient phone in E.164 format, e.g. +919876543210
     * @param msg     message body
     */
    @Async
    public void send(String toPhone, String msg) {
        if (!twilioReady) {
            System.out.println("[WhatsApp MOCK] To: " + toPhone + " | Msg: " + msg);
            return;
        }
        // Ensure E.164 format — add +91 if user provided 10-digit number
        String normalised = toPhone.startsWith("+") ? toPhone : "+91" + toPhone;
        try {
            Message message = Message.creator(
                    new PhoneNumber("whatsapp:" + normalised),
                    new PhoneNumber("whatsapp:" + fromNumber),
                    msg
            ).create();
            System.out.println("✅ WhatsApp sent – SID: " + message.getSid());
        } catch (Exception e) {
            System.err.println("❌ WhatsApp send failed: " + e.getMessage());
        }
    }
}
