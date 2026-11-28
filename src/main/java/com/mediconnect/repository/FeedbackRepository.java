
package com.mediconnect.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.mediconnect.model.Feedback;

public interface FeedbackRepository extends JpaRepository<Feedback,Long>{}
