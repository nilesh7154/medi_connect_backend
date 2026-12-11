package com.mediconnect.service;

import com.mediconnect.model.Doctor;
import com.mediconnect.repository.DoctorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DoctorService {

    private final DoctorRepository repo;

    public List<Doctor> all() {
        return repo.findAll();
    }

    public List<Doctor> available() {
        return repo.findByActiveTrueAndAvailableTrue();
    }

    public Doctor get(Long id) {
        return repo.findById(id).orElseThrow(() -> new IllegalArgumentException("Doctor not found"));
    }

    public Doctor byUserId(Long userId) {
        return repo.findByUserId(userId).orElse(null);
    }

    public Doctor save(Doctor d) {
        return repo.save(d);
    }

    public Doctor updateAvailability(Long id, boolean available) {
        Doctor d = get(id);
        d.setAvailable(available);
        return repo.save(d);
    }

    public void delete(Long id) {
        repo.deleteById(id);
    }
}
