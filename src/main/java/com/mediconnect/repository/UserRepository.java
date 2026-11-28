package com.mediconnect.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.mediconnect.model.User;

public interface UserRepository extends JpaRepository<User, Long> {

    User findByEmail(String email);

}