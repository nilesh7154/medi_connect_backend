
package com.mediconnect.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Data
public class Patient {
 @Id @GeneratedValue
 private Long id;
 private String name;
 private String phone;
 private String address;
}
