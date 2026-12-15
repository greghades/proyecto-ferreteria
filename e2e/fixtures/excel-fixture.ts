import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import * as XLSX from "xlsx";

export interface ExcelImportFixtureOptions {
  newProductCode: string;
  newProductName: string;
  duplicateCode: string;
  pricePendingCode: string;
  pricePendingName: string;
}

export function createExcelImportFixture(opts: ExcelImportFixtureOptions): string {
  const rows = [
    {
      codigo: opts.newProductCode,
      nombre: opts.newProductName,
      categoria: "Herramientas",
      unidad_base: "Unidad",
      costo_usd: 10,
      margen_pct: 40,
      precio_venta_usd: 14,
      oferta_usd: 12.5,
      stock_inicial: 12,
      stock_minimo: 3,
    },
    {
      codigo: opts.duplicateCode,
      nombre: "Producto Duplicado E2E",
      categoria: "Herramientas",
      unidad_base: "Unidad",
      costo_usd: 5,
      margen_pct: 40,
      precio_venta_usd: 7,
      oferta_usd: "",
      stock_inicial: 4,
      stock_minimo: 2,
    },
    {
      codigo: opts.pricePendingCode,
      nombre: opts.pricePendingName,
      categoria: "Herramientas",
      unidad_base: "Unidad",
      costo_usd: 0,
      margen_pct: 40,
      precio_venta_usd: 0,
      oferta_usd: "",
      stock_inicial: 5,
      stock_minimo: 1,
    },
  ];

  const wb = XLSX.utils.book_new();
  const ws = XLSX.utils.json_to_sheet(rows);
  XLSX.utils.book_append_sheet(wb, ws, "productos");

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "ferreteria-e2e-xlsx-"));
  const filePath = path.join(tmpDir, "importacion-e2e.xlsx");
  XLSX.writeFile(wb, filePath);
  return filePath;
}
