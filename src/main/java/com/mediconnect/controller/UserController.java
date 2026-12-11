package com.mediconnect.controller;

import com.mediconnect.dto.LoginRequest;
import com.mediconnect.model.User;
import com.mediconnect.repository.UserRepository;
import com.mediconnect.security.JwtUtil;
import com.mediconnect.service.EmailNotificationService;
import com.mediconnect.service.UserService;
import com.mediconnect.service.WhatsAppNotificationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/users")
public class UserController {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtUtil jwtUtil;

    @Autowired
    private WhatsAppNotificationService whatsAppNotificationService;

    @Autowired
    private EmailNotificationService emailNotificationService;

    @PostMapping("/register")
    public ResponseEntity<?> registerUser(@RequestBody User user) {
        if (user.getEmail() == null || user.getEmail().isBlank()
                || user.getPassword() == null || user.getPassword().isBlank()
                || user.getName() == null || user.getName().isBlank()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Name, email, and password are required");
        }
        if (userRepository.findByEmail(user.getEmail().trim()) != null) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("Email already registered");
        }
        user.setEmail(user.getEmail().trim());
        if (user.getRole() == null || user.getRole().isBlank()) {
            user.setRole("PATIENT");
        }

        User saved = userService.registerUser(user);

        // Send WhatsApp + Email registration welcome message only after successful DB save
        if ("PATIENT".equalsIgnoreCase(saved.getRole())) {
            whatsAppNotificationService.sendRegistrationSuccess(saved);
            emailNotificationService.sendRegistrationSuccess(saved);
        }

        String token = jwtUtil.generateToken(saved.getEmail());
        Map<String, Object> body = new HashMap<>();
        body.put("token", token);
        body.put("id", saved.getId());
        body.put("name", saved.getName());
        body.put("email", saved.getEmail());
        body.put("role", saved.getRole());
        body.put("phone", saved.getPhone());
        return ResponseEntity.status(HttpStatus.CREATED).body(body);
    }

    @PostMapping("/login")
    public ResponseEntity<?> loginUser(@RequestBody LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail());

        if (user == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("User not found");
        }

        if (!user.getPassword().equals(request.getPassword())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid password");
        }

        String token = jwtUtil.generateToken(user.getEmail());
        Map<String, Object> body = new HashMap<>();
        body.put("token", token);
        body.put("id", user.getId());
        body.put("name", user.getName());
        body.put("email", user.getEmail());
        body.put("role", user.getRole());
        body.put("phone", user.getPhone());
        return ResponseEntity.ok(body);
    }

    @GetMapping
    public List<Map<String, Object>> getAllUsers() {
        return userRepository.findAll().stream().map(u -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", u.getId());
            m.put("name", u.getName());
            m.put("email", u.getEmail());
            m.put("phone", u.getPhone());
            m.put("role", u.getRole());
            return m;
        }).collect(Collectors.toList());
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateUser(@PathVariable Long id, @RequestBody User updated) {
        User u = userRepository.findById(id).orElse(null);
        if (u == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("User not found");
        }
        if (updated.getName() != null) u.setName(updated.getName());
        if (updated.getEmail() != null) u.setEmail(updated.getEmail());
        if (updated.getPhone() != null) u.setPhone(updated.getPhone());
        if (updated.getRole() != null) u.setRole(updated.getRole());
        if (updated.getPassword() != null && !updated.getPassword().isBlank()) {
            u.setPassword(updated.getPassword());
        }
        User saved = userRepository.save(u);
        Map<String, Object> body = new HashMap<>();
        body.put("id", saved.getId());
        body.put("name", saved.getName());
        body.put("email", saved.getEmail());
        body.put("phone", saved.getPhone());
        body.put("role", saved.getRole());
        return ResponseEntity.ok(body);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteUser(@PathVariable Long id) {
        if (!userRepository.existsById(id)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("User not found");
        }
        userRepository.deleteById(id);
        return ResponseEntity.ok("Deleted");
    }
}
