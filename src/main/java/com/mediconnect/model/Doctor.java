package com.mediconnect.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Data
public class Doctor {
    @Id
    @GeneratedValue
    private Long id;
    private String name;
    private String specialization;
    private int experience;
    private double fees;
    private String clinicAddress;
    private double latitude;
    private double longitude;

    private String phone;
    private String email;
    private Long userId;

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private boolean available = true;
}
