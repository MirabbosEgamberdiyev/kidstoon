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
        private String merchantId = "payme_test_merchant_id";
        private String secretKey = "payme_test_secret_key";
        private boolean testMode = true;
    }

    @Data
    public static class ClickConfig {
        private String serviceId = "click_test_service_id";
        private String merchantId = "click_test_merchant_id";
        private String secretKey = "click_test_secret_key";
    }

    @Data
    public static class StripeConfig {
        private String apiKey = "sk_test_mock";
        private String webhookSecret = "whsec_mock";
    }
}
