package uz.kidstoon.api.controller.payment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.payment.payme.PaymeMerchantService;

import java.util.Map;

@Tag(name = "Payme Merchant", description = "Official Payme Merchant JSON-RPC 2.0 Webhook Callback API")
@RestController
@RequestMapping("/api/v1/payments/payme")
@RequiredArgsConstructor
public class PaymeCallbackController {

    private final PaymeMerchantService paymeMerchantService;

    @Operation(summary = "Handle Payme JSON-RPC 2.0 transaction protocol callback")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> handleCallback(
            @RequestBody String body,
            @RequestHeader(value = "Authorization", required = false) String authHeader
    ) {
        Map<String, Object> response = paymeMerchantService.handleRequest(body, authHeader);
        return ResponseEntity.ok(response);
    }
}
