package uz.kidstoon.storage.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Getter
@Setter
@Configuration
@ConfigurationProperties(prefix = "kidstoon.storage")
public class StorageProperties {

    private String endpoint = "http://localhost:9000";
    private String region = "us-east-1";
    private String bucket = "kidstoon-assets";
    private String accessKey = "minioadmin";
    private String secretKey = "minioadmin_secret";
    private int intermediateRetentionDays = 7;
}
