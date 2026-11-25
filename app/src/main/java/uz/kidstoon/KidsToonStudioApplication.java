package uz.kidstoon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication(scanBasePackages = "uz.kidstoon")
@ConfigurationPropertiesScan(basePackages = "uz.kidstoon")
public class KidsToonStudioApplication {

    public static void main(String[] args) {
        SpringApplication.run(KidsToonStudioApplication.class, args);
    }
}
