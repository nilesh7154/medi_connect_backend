
package com.mediconnect.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import com.mediconnect.model.Feedback;
import com.mediconnect.repository.FeedbackRepository;

@RestController
@RequestMapping("/api/feedback")
@RequiredArgsConstructor
public class FeedbackController {

 private final FeedbackRepository repo;

 @PostMapping
 public Feedback add(@RequestBody Feedback f){
  return repo.save(f);
 }

 @GetMapping
 public List<Feedback> all(){
  return repo.findAll();
 }
}
