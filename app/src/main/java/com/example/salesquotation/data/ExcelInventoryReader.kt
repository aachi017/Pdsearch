package com.example.salesquotation.data

import com.example.salesquotation.model.InventoryItem
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.WorkbookFactory
import java.io.InputStream

object ExcelInventoryReader {

    /**
     * Reads inventory items from an Excel (.xlsx or .xls) InputStream.
     * Supports flexible header names (SKU/Code, Name/Description, Category, Unit, Price, Stock/Qty).
     */
    fun readFromStream(inputStream: InputStream): List<InventoryItem> {
        val items = mutableListOf<InventoryItem>()
        WorkbookFactory.create(inputStream).use { workbook ->
            val sheet = workbook.getSheetAt(0) ?: return emptyList()
            val rowIterator = sheet.rowIterator()
            if (!rowIterator.hasNext()) return emptyList()

            val headerRow = rowIterator.next()
            val colMap = mutableMapOf<String, Int>()
            for (cell in headerRow) {
                val key = getCellText(cell).trim().lowercase()
                if (key.isNotEmpty()) {
                    colMap[key] = cell.columnIndex
                }
            }

            val skuIdx = findCol(colMap, listOf("sku", "code", "item code", "id", "part no")) ?: 0
            val nameIdx = findCol(colMap, listOf("name", "item name", "description", "product", "item")) ?: 1
            val catIdx = findCol(colMap, listOf("category", "group", "type")) ?: 2
            val unitIdx = findCol(colMap, listOf("unit", "uom")) ?: 3
            val priceIdx = findCol(colMap, listOf("price", "unit price", "rate", "cost")) ?: 4
            val stockIdx = findCol(colMap, listOf("stock", "qty", "quantity", "available")) ?: 5

            while (rowIterator.hasNext()) {
                val row = rowIterator.next()
                val name = getCellText(row.getCell(nameIdx)).trim()
                val sku = getCellText(row.getCell(skuIdx)).trim()
                if (name.isEmpty() && sku.isEmpty()) continue

                val category = getCellText(row.getCell(catIdx)).trim().ifEmpty { "General" }
                val unit = getCellText(row.getCell(unitIdx)).trim().ifEmpty { "pcs" }
                val price = getCellNumeric(row.getCell(priceIdx))
                val stock = getCellNumeric(row.getCell(stockIdx)).toInt()

                items.add(
                    InventoryItem(
                        sku = sku.ifEmpty { "ITEM-${row.rowNum}" },
                        name = name.ifEmpty { sku },
                        category = category,
                        unit = unit,
                        unitPrice = price,
                        stock = stock
                    )
                )
            }
        }
        return items
    }

    private fun findCol(colMap: Map<String, Int>, candidates: List<String>): Int? {
        for (c in candidates) {
            colMap[c]?.let { return it }
        }
        return null
    }

    private fun getCellText(cell: Cell?): String {
        if (cell == null) return ""
        return when (cell.cellType) {
            CellType.STRING -> cell.stringCellValue ?: ""
            CellType.NUMERIC -> {
                val d = cell.numericCellValue
                if (d == d.toLong().toDouble()) d.toLong().toString() else d.toString()
            }
            CellType.BOOLEAN -> cell.booleanCellValue.toString()
            CellType.FORMULA -> try {
                cell.stringCellValue
            } catch (_: Exception) {
                cell.numericCellValue.toString()
            }
            else -> ""
        }
    }

    private fun getCellNumeric(cell: Cell?): Double {
        if (cell == null) return 0.0
        return when (cell.cellType) {
            CellType.NUMERIC -> cell.numericCellValue
            CellType.STRING -> cell.stringCellValue.replace(",", "").trim().toDoubleOrNull() ?: 0.0
            CellType.FORMULA -> try {
                cell.numericCellValue
            } catch (_: Exception) {
                0.0
            }
            else -> 0.0
        }
    }
}
