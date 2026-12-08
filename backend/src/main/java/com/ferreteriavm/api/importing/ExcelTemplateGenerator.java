package com.ferreteriavm.api.importing;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

@Component
public class ExcelTemplateGenerator {

    public static final List<String> CANONICAL_HEADERS = List.of(
            "codigo",
            "Productos",
            "compra",
            "oferta $",
            "venta bcv");

    public byte[] generateCsvTemplate() {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append(String.join(",", CANONICAL_HEADERS)).append("\r\n");
        sb.append("ALGX800,Cable THW #12 (ejemplo),1.250000,1.50,1.7500\r\n");
        sb.append(",Tornillo drywall 1 pulgada (autogenera código),0,,\r\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] generateXlsxTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("ventas");

            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFont(headerFont);

            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < CANONICAL_HEADERS.size(); i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(CANONICAL_HEADERS.get(i));
                cell.setCellStyle(headerStyle);
            }

            Row example1 = sheet.createRow(1);
            example1.createCell(0).setCellValue("ALGX800");
            example1.createCell(1).setCellValue("Cable THW #12 (ejemplo)");
            example1.createCell(2).setCellValue(1.25);
            example1.createCell(3).setCellValue(1.50);
            example1.createCell(4).setCellValue(1.75);

            Row example2 = sheet.createRow(2);
            example2.createCell(1).setCellValue("Tornillo drywall 1 pulgada (autogenera código)");
            example2.createCell(2).setCellValue(0);

            for (int i = 0; i < CANONICAL_HEADERS.size(); i++) {
                sheet.autoSizeColumn(i);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar la plantilla XLSX", ex);
        }
    }
}
