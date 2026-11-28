
package com.mediconnect.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;
import com.mediconnect.model.Doctor;
import com.mediconnect.repository.DoctorRepository;

@Service
@RequiredArgsConstructor
public class DoctorService {

 private final DoctorRepository repo;

 public List<Doctor> all(){ return repo.findAll(); }

 public Doctor get(Long id){ return repo.findById(id).orElseThrow(); }

 public Doctor save(Doctor d){ return repo.save(d); }

 public void delete(Long id){ repo.deleteById(id); }
}
