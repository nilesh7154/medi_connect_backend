
package com.mediconnect.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Data
public class Feedback {
 @Id @GeneratedValue
 private Long id;
 private Long appointmentId;
 private int rating;
 private String comment;
}
