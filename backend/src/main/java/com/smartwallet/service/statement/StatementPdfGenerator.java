package com.smartwallet.service.statement;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfWriter;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

@Component
public class StatementPdfGenerator {

    private static final Color BRAND = new Color(35, 122, 82);
    private static final Color INK = new Color(34, 47, 40);
    private static final Color MUTED = new Color(101, 116, 106);
    private static final Color GREEN = new Color(35, 122, 82);
    private static final Color PALE_GREEN = new Color(232, 244, 236);
    private static final Color PALE = new Color(247, 249, 247);
    private static final Color BORDER = new Color(218, 226, 220);
    private static final Font BODY = new Font(Font.HELVETICA, 8, Font.NORMAL, INK);
    private static final Font SMALL = new Font(Font.HELVETICA, 7, Font.NORMAL, MUTED);
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH_FORMAT =
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    private static final Locale INDIA = Locale.forLanguageTag("en-IN");

    public byte[] generate(StatementPdfData statement) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 40, 50);
        try {
            PdfWriter writer = PdfWriter.getInstance(document, output);
            writer.setPageEvent(new PageFooter());
            document.addTitle("SmartWallet statement " + statement.invoiceNumber());
            document.addAuthor("SmartWallet");
            document.open();

            addHeader(document);
            addInvoiceDetails(document, statement);
            addCustomerDetails(document, statement);
            addSummary(document, statement);
            addTransactions(document, statement.items());
            addCategorySummary(document, statement.categoryExpenses());
            addThankYou(document);
            document.close();
            return output.toByteArray();
        } catch (DocumentException exception) {
            throw new IllegalStateException("Could not build statement PDF", exception);
        } finally {
            if (document.isOpen()) {
                document.close();
            }
            try {
                output.close();
            } catch (IOException exception) {
                throw new IllegalStateException("Could not finish statement PDF", exception);
            }
        }
    }

    private void addHeader(Document document) throws DocumentException {
        PdfPTable header = new PdfPTable(new float[] {0.8f, 3.2f, 2.4f});
        header.setWidthPercentage(100);
        header.setSpacingAfter(16);

        PdfPCell logo = new PdfPCell();
        logo.setBorder(Rectangle.NO_BORDER);
        logo.setVerticalAlignment(Element.ALIGN_MIDDLE);
        logo.setPadding(0);
        logo.addElement(loadLogo());
        header.addCell(logo);

        PdfPCell brand = new PdfPCell();
        brand.setBorder(Rectangle.NO_BORDER);
        brand.setVerticalAlignment(Element.ALIGN_MIDDLE);
        brand.addElement(new Paragraph("SmartWallet", new Font(Font.HELVETICA, 19, Font.BOLD, INK)));
        Paragraph tagline = new Paragraph("A clearer view of your money.", SMALL);
        tagline.setSpacingBefore(3);
        brand.addElement(tagline);
        header.addCell(brand);

        PdfPCell title = new PdfPCell();
        title.setBorder(Rectangle.NO_BORDER);
        title.setHorizontalAlignment(Element.ALIGN_RIGHT);
        title.setVerticalAlignment(Element.ALIGN_MIDDLE);
        Paragraph statementTitle = new Paragraph(
                "MONTHLY STATEMENT", new Font(Font.HELVETICA, 12, Font.BOLD, BRAND));
        statementTitle.setAlignment(Element.ALIGN_RIGHT);
        title.addElement(statementTitle);
        header.addCell(title);
        document.add(header);
    }

    private Image loadLogo() {
        try (InputStream input = getClass().getResourceAsStream("/static/images/smartwallet-mark.png")) {
            if (input == null) {
                throw new IllegalStateException("SmartWallet PDF logo resource is missing");
            }
            Image image = Image.getInstance(input.readAllBytes());
            image.scaleToFit(40, 40);
            return image;
        } catch (IOException | DocumentException exception) {
            throw new IllegalStateException("Could not load the SmartWallet PDF logo", exception);
        }
    }

    private void addInvoiceDetails(Document document, StatementPdfData statement) throws DocumentException {
        PdfPTable invoice = new PdfPTable(new float[] {1.6f, 1.4f, 2f});
        invoice.setWidthPercentage(100);
        invoice.setSpacingAfter(14);
        addInvoiceCell(invoice, "INVOICE NO.", statement.invoiceNumber());
        addInvoiceCell(invoice, "GENERATED", LocalDate.now().format(DATE_FORMAT));
        addInvoiceCell(invoice, "STATEMENT PERIOD", statement.month().format(MONTH_FORMAT));
        document.add(invoice);
    }

    private void addCustomerDetails(Document document, StatementPdfData statement) throws DocumentException {
        Paragraph heading = new Paragraph("CUSTOMER", new Font(Font.HELVETICA, 8, Font.BOLD, BRAND));
        heading.setSpacingAfter(4);
        document.add(heading);

        PdfPTable customer = new PdfPTable(1);
        customer.setWidthPercentage(100);
        customer.setSpacingAfter(12);
        customer.addCell(valueCell(statement.userName(), true));
        customer.addCell(valueCell(statement.email(), true));
        customer.addCell(valueCell(statement.phone(), true));
        document.add(customer);
    }

    private void addSummary(Document document, StatementPdfData statement) throws DocumentException {
        Paragraph heading = new Paragraph("MONTHLY SUMMARY", new Font(Font.HELVETICA, 9, Font.BOLD, INK));
        heading.setSpacingAfter(5);
        document.add(heading);

        PdfPTable summary = new PdfPTable(4);
        summary.setWidthPercentage(100);
        summary.setSpacingAfter(14);
        addSummaryCell(summary, "TOTAL INCOME", money(statement.income()));
        addSummaryCell(summary, "TOTAL EXPENSES", money(statement.expenses()));
        addSummaryCell(summary, "SAVINGS CONTRIBUTION", money(statement.savingsContribution()));
        addSummaryCell(summary, "CLOSING BALANCE", money(statement.closingBalance()));
        document.add(summary);
    }

    private void addTransactions(Document document, List<StatementItem> transactions)
            throws DocumentException {
        Paragraph heading = new Paragraph("TRANSACTION DETAILS", new Font(Font.HELVETICA, 10, Font.BOLD, INK));
        heading.setSpacingAfter(6);
        document.add(heading);

        PdfPTable table = new PdfPTable(new float[] {0.4f, 0.9f, 1.1f, 1.7f, 1.1f, 1.05f, 1f});
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        table.setSplitRows(true);
        for (String column : new String[] {
                "#", "Date", "Category", "Description", "Payment mode", "Type", "Amount (INR)"}) {
            table.addCell(headerCell(column));
        }

        if (transactions.isEmpty()) {
            PdfPCell empty = new PdfPCell(new Phrase(
                    "No income, expenses, or savings activity was recorded for this month.", BODY));
            empty.setColspan(7);
            empty.setPadding(9);
            empty.setBorderColor(BORDER);
            table.addCell(empty);
        } else {
            boolean alternate = false;
            int rowNumber = 1;
            for (StatementItem transaction : transactions) {
                Color background = alternate ? PALE : Color.WHITE;
                table.addCell(bodyCell(String.valueOf(rowNumber++), background, Element.ALIGN_CENTER));
                table.addCell(bodyCell(transaction.date().format(DATE_FORMAT), background, Element.ALIGN_LEFT));
                table.addCell(bodyCell(transaction.category(), background, Element.ALIGN_LEFT));
                table.addCell(bodyCell(transaction.description(), background, Element.ALIGN_LEFT));
                table.addCell(bodyCell(transaction.paymentMode(), background, Element.ALIGN_LEFT));
                table.addCell(bodyCell(displayType(transaction.type()), background, Element.ALIGN_LEFT));

                Font amountFont = new Font(
                        Font.HELVETICA,
                        8,
                        Font.BOLD,
                        isIncome(transaction.type()) ? GREEN : INK);
                PdfPCell amount = bodyCell(amountText(transaction), background, Element.ALIGN_RIGHT);
                amount.setPhrase(new Phrase(amountText(transaction), amountFont));
                table.addCell(amount);
                alternate = !alternate;
            }
        }
        document.add(table);
    }

    private void addCategorySummary(Document document, List<StatementCategory> categories)
            throws DocumentException {
        Paragraph heading = new Paragraph(
                "EXPENSE SUMMARY BY CATEGORY", new Font(Font.HELVETICA, 9, Font.BOLD, INK));
        heading.setSpacingBefore(13);
        heading.setSpacingAfter(6);
        document.add(heading);

        PdfPTable summary = new PdfPTable(new float[] {3, 1.2f, 1});
        summary.setWidthPercentage(76);
        summary.setHeaderRows(1);
        summary.addCell(headerCell("Category"));
        summary.addCell(headerCell("Amount (INR)"));
        summary.addCell(headerCell("Share"));
        if (categories.isEmpty()) {
            PdfPCell empty = new PdfPCell(new Phrase("No expenses this month.", SMALL));
            empty.setColspan(3);
            empty.setPadding(8);
            empty.setBorderColor(BORDER);
            summary.addCell(empty);
        } else {
            boolean alternate = false;
            for (StatementCategory category : categories) {
                Color background = alternate ? PALE : Color.WHITE;
                summary.addCell(bodyCell(category.category(), background, Element.ALIGN_LEFT));
                summary.addCell(bodyCell(money(category.amount()), background, Element.ALIGN_RIGHT));
                summary.addCell(bodyCell(category.percentage().toPlainString() + "%", background,
                        Element.ALIGN_RIGHT));
                alternate = !alternate;
            }
        }
        document.add(summary);
    }

    private void addThankYou(Document document) throws DocumentException {
        Paragraph note = new Paragraph(
                "Thank you for using SmartWallet.",
                new Font(Font.HELVETICA, 9, Font.ITALIC, MUTED));
        note.setSpacingBefore(15);
        document.add(note);
    }

    private static void addInvoiceCell(PdfPTable table, String label, String value) {
        PdfPCell cell = new PdfPCell();
        cell.setBorderColor(BORDER);
        cell.setBackgroundColor(PALE);
        cell.setPadding(8);
        cell.addElement(new Paragraph(label, new Font(Font.HELVETICA, 7, Font.BOLD, MUTED)));
        Paragraph content = new Paragraph(value, new Font(Font.HELVETICA, 9, Font.BOLD, INK));
        content.setSpacingBefore(3);
        cell.addElement(content);
        table.addCell(cell);
    }

    private static void addSummaryCell(PdfPTable table, String label, String amount) {
        PdfPCell cell = new PdfPCell();
        cell.setBorderColor(BORDER);
        cell.setBackgroundColor(PALE_GREEN);
        cell.setPadding(8);
        cell.addElement(new Paragraph(label, new Font(Font.HELVETICA, 7, Font.BOLD, MUTED)));
        Paragraph value = new Paragraph(amount, new Font(Font.HELVETICA, 10, Font.BOLD, BRAND));
        value.setSpacingBefore(4);
        cell.addElement(value);
        table.addCell(cell);
    }

    private static PdfPCell headerCell(String value) {
        PdfPCell cell = new PdfPCell(new Phrase(value, new Font(Font.HELVETICA, 7, Font.BOLD, Color.WHITE)));
        cell.setBackgroundColor(BRAND);
        cell.setBorderColor(BRAND);
        cell.setPadding(6);
        return cell;
    }

    private static PdfPCell bodyCell(String value, Color background, int alignment) {
        PdfPCell cell = new PdfPCell(new Phrase(
                value == null || value.isBlank() ? "-" : value, BODY));
        cell.setBackgroundColor(background);
        cell.setBorderColor(BORDER);
        cell.setPadding(5);
        cell.setHorizontalAlignment(alignment);
        return cell;
    }

    private static PdfPCell valueCell(String value, boolean boxed) {
        PdfPCell cell = new PdfPCell(new Phrase(
                value == null || value.isBlank() ? "-" : value, BODY));
        cell.setBorder(boxed ? Rectangle.BOTTOM : Rectangle.NO_BORDER);
        cell.setBorderColor(BORDER);
        cell.setPadding(4);
        return cell;
    }

    private static String displayType(String type) {
        return switch (type) {
            case "INCOME" -> "Income";
            case "EXPENSE" -> "Expense";
            case "SAVINGS_CONTRIBUTION" -> "Savings in";
            case "SAVINGS_WITHDRAWAL" -> "Savings out";
            default -> type;
        };
    }

    private static boolean isIncome(String type) {
        return "INCOME".equals(type) || "SAVINGS_CONTRIBUTION".equals(type);
    }

    private static String amountText(StatementItem item) {
        String prefix = switch (item.type()) {
            case "INCOME", "SAVINGS_CONTRIBUTION" -> "+ ";
            default -> "- ";
        };
        return prefix + money(item.amount());
    }

    private static String money(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(INDIA);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return "INR " + format.format(amount);
    }

    private static class PageFooter extends PdfPageEventHelper {

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfPTable footer = new PdfPTable(new float[] {4, 1});
            try {
                footer.setTotalWidth(document.getPageSize().getWidth()
                        - document.leftMargin() - document.rightMargin());
                footer.getDefaultCell().setBorder(Rectangle.TOP);
                footer.getDefaultCell().setBorderColor(BORDER);
                footer.getDefaultCell().setPaddingTop(6);
                footer.getDefaultCell().setHorizontalAlignment(Element.ALIGN_LEFT);
                footer.addCell(new Phrase("This is a system-generated statement.", SMALL));
                footer.getDefaultCell().setHorizontalAlignment(Element.ALIGN_RIGHT);
                footer.addCell(new Phrase("Page " + writer.getPageNumber(), SMALL));
                footer.writeSelectedRows(
                        0, -1, document.leftMargin(), document.bottomMargin() - 6,
                        writer.getDirectContent());
            } catch (DocumentException exception) {
                throw new IllegalStateException("Could not add PDF page footer", exception);
            }
        }
    }
}
