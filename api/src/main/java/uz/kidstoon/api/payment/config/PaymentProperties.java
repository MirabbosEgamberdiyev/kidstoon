package uz.kidstoon.api.payment.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Data
@Configuration
@ConfigurationProperties(prefix = "kidstoon.payment")
public class PaymentProperties {

    private PaymeConfig payme = new PaymeConfig();
    private ClickConfig click = new ClickConfig();
    private StripeConfig stripe = new StripeConfig();

    @Data
    public static class PaymeConfig {
        private String merchantId;
        private String secretKey;
        private boolean testMode = false;
    }

    @Data
    public static class ClickConfig {
        private String serviceId;
        private String merchantId;
        private String secretKey;
    }

    @Data
    public static class StripeConfig {
        private String apiKey;
        private String webhookSecret;
    }
}
