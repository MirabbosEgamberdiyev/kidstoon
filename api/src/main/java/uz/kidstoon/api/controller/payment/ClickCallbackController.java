package uz.kidstoon.api.controller.payment;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.payment.click.ClickShopService;

import java.util.Map;

@Tag(name = "Click Shop", description = "Official Click Shop API (Prepare and Complete actions)")
@RestController
@RequestMapping("/api/v1/payments/click")
@RequiredArgsConstructor
public class ClickCallbackController {

    private final ClickShopService clickShopService;

    @Operation(summary = "Handle Click Prepare request (action = 0)")
    @PostMapping(value = "/prepare", consumes = {MediaType.APPLICATION_FORM_URLENCODED_VALUE, MediaType.APPLICATION_JSON_VALUE}, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> prepare(@RequestParam Map<String, String> params) {
        Map<String, Object> response = clickShopService.handlePrepare(params);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Handle Click Complete request (action = 1)")
    @PostMapping(value = "/complete", consumes = {MediaType.APPLICATION_FORM_URLENCODED_VALUE, MediaType.APPLICATION_JSON_VALUE}, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String, Object>> complete(@RequestParam Map<String, String> params) {
        Map<String, Object> response = clickShopService.handleComplete(params);
        return ResponseEntity.ok(response);
    }
}
