package com.queueease;

import com.queueease.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class QueueEaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(QueueEaseApplication.class, args);
    }
}
