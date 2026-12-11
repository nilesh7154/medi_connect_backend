package com.mediconnect.controller;

import com.mediconnect.model.Doctor;
import com.mediconnect.service.DoctorService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/doctors")
@RequiredArgsConstructor
public class DoctorController {

    private final DoctorService service;

    @GetMapping
    public List<Doctor> all(@RequestParam(required = false, defaultValue = "false") boolean availableOnly) {
        return availableOnly ? service.available() : service.all();
    }

    @PostMapping
    public Doctor create(@RequestBody Doctor d) {
        return service.save(d);
    }

    @GetMapping("/{id}")
    public Doctor one(@PathVariable Long id) {
        return service.get(id);
    }

    @GetMapping("/user/{userId}")
    public Doctor byUserId(@PathVariable Long userId) {
        return service.byUserId(userId);
    }

    @PutMapping("/{id}")
    public Doctor update(@PathVariable Long id, @RequestBody Doctor updated) {
        Doctor d = service.get(id);
        if (updated.getName() != null) d.setName(updated.getName());
        if (updated.getSpecialization() != null) d.setSpecialization(updated.getSpecialization());
        if (updated.getExperience() > 0) d.setExperience(updated.getExperience());
        if (updated.getFees() > 0) d.setFees(updated.getFees());
        if (updated.getClinicAddress() != null) d.setClinicAddress(updated.getClinicAddress());
        if (updated.getPhone() != null) d.setPhone(updated.getPhone());
        if (updated.getEmail() != null) d.setEmail(updated.getEmail());
        if (updated.getUserId() != null) d.setUserId(updated.getUserId());
        d.setActive(updated.isActive());
        d.setAvailable(updated.isAvailable());
        return service.save(d);
    }

    @PatchMapping("/{id}/availability")
    public Doctor updateAvailability(@PathVariable Long id, @RequestBody Map<String, Boolean> body) {
        boolean available = body.getOrDefault("available", true);
        return service.updateAvailability(id, available);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable Long id) {
        service.delete(id);
    }
}
