
package com.team.edumarket;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.FilterType;

@SpringBootApplication
@ComponentScan(
    basePackages = {
        "com.team.edumarket",
        "com.edumarket.core"
    },
    excludeFilters = {
        @ComponentScan.Filter(
            type = FilterType.REGEX,
            pattern = "com\\.edumarket\\.core\\.config\\.SecurityConfig"
        )
    }
)
public class EdumarketApplication {

    public static void main(String[] args) {
        SpringApplication.run(EdumarketApplication.class, args);
    }
}
