
package com.mediconnect.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import com.mediconnect.service.DoctorService;
import com.mediconnect.model.Doctor;

@RestController
@RequestMapping("/api/doctors")
@RequiredArgsConstructor
public class DoctorController {

 private final DoctorService service;

 @GetMapping
 public List<Doctor> all(){
  return service.all();
 }

 @PostMapping
 public Doctor create(@RequestBody Doctor d){
  return service.save(d);
 }

 @GetMapping("/{id}")
 public Doctor one(@PathVariable Long id){
  return service.get(id);
 }

 @DeleteMapping("/{id}")
 public void delete(@PathVariable Long id){
  service.delete(id);
 }
}
