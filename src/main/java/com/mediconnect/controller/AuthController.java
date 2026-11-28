package com.mediconnect.controller;

import java.util.ArrayList;
import java.util.List;

import org.springframework.web.bind.annotation.*;

import com.mediconnect.model.User;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private List<User> users = new ArrayList<>();

    @PostMapping("/register")
    public String register(@RequestBody User u) {

        for (User x : users) {

            if (x.getEmail().equals(u.getEmail())) {
                return "User already exists";
            }
        }

        users.add(u);
        return "Registration successful";
    }

    @PostMapping("/login")
    public String login(@RequestBody User u) {

        for (User x : users) {

            if (x.getEmail().equals(u.getEmail()) &&
                x.getPassword().equals(u.getPassword())) {

                return "Login successful";
            }
        }

        return "Invalid credentials";
    }
}