
package com.mediconnect.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.mediconnect.model.Doctor;

public interface DoctorRepository extends JpaRepository<Doctor,Long>{}
