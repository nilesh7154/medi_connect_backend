package com.mediconnect.service;

import java.util.List;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

import com.mediconnect.model.Appointment;
import com.mediconnect.repository.AppointmentRepository;

@Service
@RequiredArgsConstructor
public class AppointmentService {

    private final AppointmentRepository repo;

    // Book appointment
    public Appointment book(Appointment a) {

        List<Appointment> existing = repo.findAll();

        for (Appointment x : existing) {

            if (x.getDoctorId().equals(a.getDoctorId()) &&
                x.getDate().equals(a.getDate()) &&
                x.getTime().equals(a.getTime())) {

                throw new RuntimeException("Doctor already booked for this slot");
            }
        }

        a.setStatus("BOOKED");

        return repo.save(a);
    }

    // Get all appointments
    public List<Appointment> all() {
        return repo.findAll();
    }
}