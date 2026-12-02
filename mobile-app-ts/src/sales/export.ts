import * as FileSystem from 'expo-file-system';
import * as Sharing from 'expo-sharing';
import { allLocalSales } from '../db/sales';

/**
 * CSV para abrir en Excel (separador ";" y BOM UTF-8: Excel en español lo
 * interpreta directo). Datos crudos, sin formato fiscal (AGENTS.md §4).
 */
function cell(value: string): string {
  return `"${value.replace(/"/g, '""')}"`;
}

function money(cents: number): string {
  return (cents / 100).toFixed(2).replace('.', ',');
}

export async function exportSalesCsv(): Promise<number> {
  const sales = await allLocalSales();
  if (sales.length === 0) {
    throw new Error('Todavía no hay ventas registradas');
  }
  const header = [
    'fecha',
    'codigo',
    'descripcion',
    'cantidad',
    'precio_unitario_bs',
    'total_bs',
    'es_fiscal_siat',
  ];
  const rows = sales.map((sale) =>
    [
      cell(sale.createdAt),
      cell(sale.internalCode ?? ''),
      cell(sale.description ?? ''),
      String(sale.quantity),
      money(sale.unitPriceCents),
      money(sale.unitPriceCents * sale.quantity),
      sale.esFiscalSiat ? 'SI' : 'NO',
    ].join(';'),
  );
  const csv = `\uFEFF${header.join(';')}\n${rows.join('\n')}\n`;

  if (!(await Sharing.isAvailableAsync())) {
    throw new Error('Este dispositivo no puede compartir archivos');
  }
  const stamp = new Date().toISOString().slice(0, 10);
  const uri = `${FileSystem.cacheDirectory}ventas-${stamp}.csv`;
  await FileSystem.writeAsStringAsync(uri, csv, {
    encoding: FileSystem.EncodingType.UTF8,
  });
  await Sharing.shareAsync(uri, {
    mimeType: 'text/csv',
    dialogTitle: 'Exportar ventas',
  });
  return sales.length;
}
