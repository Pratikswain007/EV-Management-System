package com.evms.Ev.managment.System.invoice;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;

import org.librepdf.openpdf.fonts.Liberation;
import org.openpdf.text.Document;
import org.openpdf.text.Element;
import org.openpdf.text.Font;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.PdfPCell;
import org.openpdf.text.pdf.PdfPTable;
import org.openpdf.text.pdf.PdfWriter;

final class InvoicePdf {
    private InvoicePdf() {
    }

    static byte[] render(InvoiceResponse invoice) throws IOException {
        var out = new ByteArrayOutputStream();
        var regular = Liberation.SANS.create(11);
        var bold = Liberation.SANS_BOLD.create(12);
        try (var document = new Document()) {
            PdfWriter.getInstance(document, out);
            document.open();
            document.add(new Paragraph((invoice.items().containsKey("EQUIPMENT") ? "Installation invoice   " : "Warranty invoice   ") + invoice.invoiceNumber(), Liberation.SANS_BOLD.create(18)));
            document.add(new Paragraph("Issued " + invoice.issueDate() + "       Due " + invoice.dueDate(), regular));
            document.add(new Paragraph("Installation request " + invoice.requestId()
                    + "       Completion report " + invoice.reportId(), regular));
            document.add(new Paragraph("Installer", bold));
            document.add(new Paragraph(invoice.companyName(), regular));
            if (invoice.gstNumber() != null) {
                document.add(new Paragraph("GSTIN " + invoice.gstNumber(), regular));
            }
            document.add(new Paragraph("Customer and installation address", bold));
            document.add(new Paragraph(invoice.customerName(), regular));
            document.add(new Paragraph(invoice.serviceAddress(), regular));

            var table = new PdfPTable(new float[]{3, 2});
            table.setSpacingBefore(24);
            table.setWidthPercentage(100);
            if (invoice.items().containsKey("EQUIPMENT")) {
                row(table, "Equipment", invoice.items().get("EQUIPMENT"), regular);
                row(table, "Labour", invoice.items().get("LABOUR"), regular);
                row(table, "Tax", invoice.items().get("TAX"), regular);
            } else {
                invoice.items().forEach((label, value) -> row(table, label + " (tax inclusive)", value, regular));
            }
            row(table, "Total", invoice.total(), bold);
            document.add(table);
        }
        return out.toByteArray();
    }

    private static void row(PdfPTable table, String label, BigDecimal amount, Font font) {
        var description = new PdfPCell(new Phrase(label, font));
        description.setPadding(9);
        table.addCell(description);
        var price = new PdfPCell(new Phrase("INR " + amount.toPlainString(), font));
        price.setHorizontalAlignment(Element.ALIGN_RIGHT);
        price.setPadding(9);
        table.addCell(price);
    }
}
