package uz.kidstoon.api.controller.payment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.payment.stripe.StripePaymentService;

import java.util.Map;

@Tag(name = "Stripe Webhooks", description = "Stripe Webhook signature verification and event processing")
@RestController
@RequestMapping("/api/v1/payments/stripe")
@RequiredArgsConstructor
public class StripeWebhookController {

    private final StripePaymentService stripePaymentService;

    @Operation(summary = "Handle Stripe event callbacks with HMAC-SHA256 signature verification")
    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Object>> webhook(
            @RequestBody String payload,
            @RequestHeader(value = "Stripe-Signature", required = false) String sigHeader
    ) {
        Map<String, Object> result = stripePaymentService.handleWebhook(payload, sigHeader);
        return ResponseEntity.ok(result);
    }
}
