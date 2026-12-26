package com.planner;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.planner.config.TimeConfig;

@SpringBootApplication
public class PentaskApplication {

    public static void main(String[] args) {
        TimeZone.setDefault(TimeZone.getTimeZone(TimeConfig.ZONE));

        SpringApplication.run(PentaskApplication.class, args);
    }

}
