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
            "nombre",
            "categoria",
            "unidad_base",
            "costo_usd",
            "margen_pct",
            "precio_venta_usd",
            "oferta_usd",
            "stock_inicial",
            "stock_minimo");

    public byte[] generateCsvTemplate() {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        sb.append(String.join(",", CANONICAL_HEADERS)).append("\r\n");
        sb.append("ALGX800,Cable THW #12 (ejemplo),Material eléctrico,Metro,1.250000,40.00,,1.50,25,10\r\n");
        sb.append(",Tornillo drywall 1 pulgada (autogenera código),Tornillería,Unidad,0.000000,,,,,5\r\n");
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    public byte[] generateXlsxTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Plantilla");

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
            example1.createCell(2).setCellValue("Material eléctrico");
            example1.createCell(3).setCellValue("Metro");
            example1.createCell(4).setCellValue(1.25);
            example1.createCell(5).setCellValue(40.0);
            example1.createCell(7).setCellValue(1.50);
            example1.createCell(8).setCellValue(25);
            example1.createCell(9).setCellValue(10);

            Row example2 = sheet.createRow(2);
            example2.createCell(1).setCellValue("Tornillo drywall 1 pulgada (autogenera código)");
            example2.createCell(2).setCellValue("Tornillería");
            example2.createCell(3).setCellValue("Unidad");
            example2.createCell(4).setCellValue(0);
            example2.createCell(9).setCellValue(5);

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
