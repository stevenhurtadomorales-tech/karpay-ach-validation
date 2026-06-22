package com.karpay.ach;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class KarpayAchValidationApplication {

    public static void main(String[] args) {
        SpringApplication.run(KarpayAchValidationApplication.class, args);
    }
}
