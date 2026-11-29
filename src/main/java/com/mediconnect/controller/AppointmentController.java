
package com.mediconnect.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;
import com.mediconnect.model.Appointment;
import com.mediconnect.service.AppointmentService;

@RestController
@RequestMapping("/api/appointments")
@RequiredArgsConstructor
public class AppointmentController {

 private final AppointmentService service;

 @PostMapping("/book")
 public Appointment book(@RequestBody Appointment a){
  return service.book(a);
 }

 @GetMapping
 public List<Appointment> all(){
  return service.all();
 }

 @GetMapping("/patient/{patientId}")
 public List<Appointment> byPatient(@PathVariable Long patientId){
  return service.byPatient(patientId);
 }

 @GetMapping("/doctor/{doctorId}")
 public List<Appointment> byDoctor(@PathVariable Long doctorId){
  return service.byDoctor(doctorId);
 }

 @PutMapping("/{id}/status")
 public Appointment updateStatus(@PathVariable Long id, @RequestBody Map<String, String> body){
  return service.updateStatus(id, body.getOrDefault("status", "CONFIRMED"));
 }

 @DeleteMapping("/{id}")
 public ResponseEntity<?> cancel(@PathVariable Long id){
  service.cancel(id);
  return ResponseEntity.ok("Cancelled");
 }
}
