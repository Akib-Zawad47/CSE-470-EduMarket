package com.edumarket.core;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableScheduling
public class EduMarketApplication {
    public static void main(String[] args) {
        SpringApplication.run(EduMarketApplication.class, args);
        System.out.println("EduMarket Spring Boot MVC Application Started!");
    }
}