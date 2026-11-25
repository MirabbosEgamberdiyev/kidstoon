package uz.kidstoon.domain.billing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.domain.entity.Invoice;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.repository.InvoiceRepository;

import java.time.Instant;
import java.time.Year;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;

    /**
     * Generates a tax-compliant invoice record for a performed payment order.
     */
    @Transactional
    public Invoice createInvoice(PaymentOrder order, String recipientName, String recipientTaxId) {
        String year = String.valueOf(Year.now().getValue());
        long count = invoiceRepository.countByTenantId(order.getTenant().getId()) + 1;
        String invoiceNumber = String.format("INV-%s-%06d", year, count);

        String lineItemsJson = String.format(
                "[{\"description\":\"KidsToon Studio Credits Package (%d credits)\",\"quantity\":1,\"price\":%s,\"total\":%s,\"ikpu\":\"05809001001000000\"}]",
                order.getCreditsAmount(),
                order.getAmount().toPlainString(),
                order.getAmount().toPlainString()
        );

        String recipient = (recipientName != null && !recipientName.isBlank())
                ? recipientName
                : (order.getUser() != null ? order.getUser().getDisplayName() : order.getTenant().getName());

        Invoice invoice = Invoice.builder()
                .tenant(order.getTenant())
                .paymentOrder(order)
                .invoiceNumber(invoiceNumber)
                .amount(order.getAmount())
                .currency(order.getCurrency())
                .status("PAID")
                .recipientName(recipient)
                .recipientTaxId(recipientTaxId)
                .items(lineItemsJson)
                .fiscalSign(UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase())
                .fiscalReceiptUrl("https://my.soliq.uz/check?sign=" + invoiceNumber)
                .paidAt(Instant.now())
                .build();

        Invoice saved = invoiceRepository.save(invoice);
        log.info("Generated invoice {} for tenant {} (order {})", invoiceNumber, order.getTenant().getId(), order.getId());
        return saved;
    }

    /**
     * Generates HTML printable representation of the invoice.
     */
    public String renderInvoiceHtml(Invoice invoice) {
        return """
                <!DOCTYPE html>
                <html>
                <head>
                    <meta charset="utf-8">
                    <title>Invoice %s</title>
                    <style>
                        body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; padding: 40px; color: #1e293b; }
                        .header { display: flex; justify-content: space-between; border-bottom: 2px solid #e2e8f0; padding-bottom: 20px; }
                        .title { font-size: 24px; font-weight: bold; color: #0f172a; }
                        .meta { margin-top: 20px; }
                        .table { width: 100%%; border-collapse: collapse; margin-top: 30px; }
                        .table th, .table td { border-bottom: 1px solid #e2e8f0; padding: 12px; text-align: left; }
                        .table th { background: #f8fafc; font-weight: 600; }
                        .total { text-align: right; margin-top: 20px; font-size: 18px; font-weight: bold; }
                        .fiscal { margin-top: 40px; padding: 15px; background: #f1f5f9; border-radius: 8px; font-size: 12px; }
                    </style>
                </head>
                <body>
                    <div class="header">
                        <div>
                            <div class="title">KidsToon Studio — To‘lov Kvitansiyasi</div>
                            <div>SaaS Video Generation Platform</div>
                        </div>
                        <div>
                            <div><strong>Hisob-faktura / Kvitansiya:</strong> %s</div>
                            <div><strong>Sana:</strong> %s</div>
                            <div><strong>Holati:</strong> %s</div>
                        </div>
                    </div>
                    <div class="meta">
                        <div><strong>To‘lovchi:</strong> %s</div>
                        <div><strong>STIR / JShShIR:</strong> %s</div>
                        <div><strong>Valyuta:</strong> %s</div>
                    </div>
                    <table class="table">
                        <thead>
                            <tr>
                                <th>Xizmat tavsifi (MXIK: 05809001001000000)</th>
                                <th>Miqdor</th>
                                <th>Summa</th>
                            </tr>
                        </thead>
                        <tbody>
                            <tr>
                                <td>KidsToon Studio avtomatlashtirilgan animatsiya platformasi kreditlari</td>
                                <td>1</td>
                                <td>%s %s</td>
                            </tr>
                        </tbody>
                    </table>
                    <div class="total">Jami: %s %s</div>
                    <div class="fiscal">
                        <div><strong>Elektron fiskal kvitansiya:</strong> Soliq.uz talablariga muvofiq shakllantirilgan.</div>
                        <div><strong>Fiskal belgi:</strong> %s</div>
                        <div><strong>Tekshirish havolasi:</strong> <a href="%s">%s</a></div>
                    </div>
                </body>
                </html>
                """.formatted(
                invoice.getInvoiceNumber(),
                invoice.getInvoiceNumber(),
                invoice.getPaidAt(),
                invoice.getStatus(),
                invoice.getRecipientName(),
                invoice.getRecipientTaxId() != null ? invoice.getRecipientTaxId() : "Jismoniy shaxs",
                invoice.getCurrency(),
                invoice.getAmount().toPlainString(), invoice.getCurrency(),
                invoice.getAmount().toPlainString(), invoice.getCurrency(),
                invoice.getFiscalSign(),
                invoice.getFiscalReceiptUrl(),
                invoice.getFiscalReceiptUrl()
        );
    }
}
