package com.mediconnect.controller;

import com.mediconnect.model.Appointment;
import com.mediconnect.model.User;
import com.mediconnect.repository.UserRepository;
import com.mediconnect.security.JwtUtil;
import com.mediconnect.service.AppointmentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/appointments")
@RequiredArgsConstructor
public class AppointmentController {

    private final AppointmentService service;
    private final JwtUtil jwtUtil;
    private final UserRepository userRepo;

    @PostMapping("/book")
    public Appointment book(@RequestBody Appointment a) {
        return service.book(a);
    }

    @GetMapping
    public List<Appointment> all(@RequestParam(required = false) String status) {
        if (status != null && !status.isBlank()) {
            return service.byStatus(status);
        }
        return service.all();
    }

    @GetMapping("/patient/{patientId}")
    public List<Appointment> byPatient(@PathVariable Long patientId) {
        return service.byPatient(patientId);
    }

    @GetMapping("/doctor/{doctorId}")
    public List<Appointment> byDoctor(@PathVariable Long doctorId) {
        return service.byDoctor(doctorId);
    }

    @PutMapping("/{id}/confirm")
    public Appointment confirm(@PathVariable Long id,
                               @RequestHeader(value = "Authorization", required = false) String authHeader) {
        User actor = resolveActor(authHeader);
        boolean isAdmin = actor != null && "ADMIN".equalsIgnoreCase(actor.getRole());
        return service.confirm(id, actor != null ? actor.getId() : null, isAdmin);
    }

    @PutMapping("/{id}/reject")
    public Appointment reject(@PathVariable Long id,
                              @RequestBody(required = false) Map<String, String> body,
                              @RequestHeader(value = "Authorization", required = false) String authHeader) {
        User actor = resolveActor(authHeader);
        boolean isAdmin = actor != null && "ADMIN".equalsIgnoreCase(actor.getRole());
        String reason = body != null ? body.get("reason") : null;
        return service.reject(id, actor != null ? actor.getId() : null, isAdmin, reason);
    }

    @PutMapping("/{id}/cancel")
    public Appointment cancelWithReason(@PathVariable Long id,
                                        @RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.get("reason") : null;
        return service.cancel(id, reason);
    }

    @PutMapping("/{id}/assign-doctor")
    public Appointment assignDoctor(@PathVariable Long id, @RequestBody Map<String, Long> body) {
        Long doctorId = body.get("doctorId");
        if (doctorId == null) {
            throw new IllegalArgumentException("doctorId is required");
        }
        return service.reassignDoctor(id, doctorId);
    }

    @PutMapping("/{id}/reschedule/request")
    public Appointment requestReschedule(@PathVariable Long id, @RequestBody Map<String, String> body) {
        return service.requestReschedule(id, body.get("date"), body.get("time"), body.get("reason"));
    }

    @PutMapping("/{id}/reschedule/approve")
    public Appointment approveReschedule(@PathVariable Long id,
                                         @RequestHeader(value = "Authorization", required = false) String authHeader) {
        User actor = resolveActor(authHeader);
        boolean isAdmin = actor != null && "ADMIN".equalsIgnoreCase(actor.getRole());
        return service.approveReschedule(id, actor != null ? actor.getId() : null, isAdmin);
    }

    @PutMapping("/{id}/status")
    public Appointment updateStatus(@PathVariable Long id,
                                    @RequestBody Map<String, String> body,
                                    @RequestHeader(value = "Authorization", required = false) String authHeader) {
        User actor = resolveActor(authHeader);
        boolean isAdmin = actor != null && "ADMIN".equalsIgnoreCase(actor.getRole());
        return service.updateStatus(id, body.getOrDefault("status", "CONFIRMED"),
                actor != null ? actor.getId() : null, isAdmin, body.get("reason"));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> cancel(@PathVariable Long id,
                                    @RequestParam(required = false) String reason) {
        return ResponseEntity.ok(service.cancel(id, reason));
    }

    private User resolveActor(String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ")) return null;
        try {
            String email = jwtUtil.extractUsername(authHeader.substring(7));
            return email != null ? userRepo.findByEmail(email) : null;
        } catch (Exception ignored) {
            return null;
        }
    }
}
