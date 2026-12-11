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

    @Column(columnDefinition = "boolean default true")
    private Boolean active = true;

    @Column(columnDefinition = "boolean default true")
    private Boolean available = true;

    public boolean isActive() {
        return active == null || active;
    }

    public boolean isAvailable() {
        return available == null || available;
    }
}
