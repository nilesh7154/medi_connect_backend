
package com.mediconnect;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync   // Required for @Async WhatsApp notifications
public class MediConnectApplication {
 public static void main(String[] args){
  SpringApplication.run(MediConnectApplication.class,args);
 }
}
