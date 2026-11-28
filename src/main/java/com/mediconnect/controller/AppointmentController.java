
package com.mediconnect.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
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
}
