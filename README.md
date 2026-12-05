# Sales Quotation Android App (Kotlin + Jetpack Compose)

## Features
- **Excel Inventory Import**: Reads `.xlsx` / `.xls` files using Apache POI (`ExcelInventoryReader.kt`).
- **Built-in Sample Data**: Automatically loads `app/src/main/assets/sample_inventory.xlsx` on startup.
- **Upload Custom Excel**: Tap the upload icon in the top bar to pick any `.xlsx` file from device storage.
- **Live Search**: Instant filtering by Item Name, SKU, or Category.
- **Prepare Quote**: Add/remove items, set **Customer Name**, **Quote Ref**, **Quote Date** (with Date Picker), **VAT %**, and Notes.
- **Export & Share**: Share formatted quotation as plain text (WhatsApp/Email) or generate an A4 PDF via Android `PdfDocument`.

## Expected Excel Columns
The reader matches headers case-insensitively (or falls back to column order):
`SKU` | `Name` | `Category` | `Unit` | `Price` | `Stock`

## How to Run
1. Open the `SalesQuotationApp` folder in **Android Studio**.
2. Let Gradle sync and download dependencies (including `org.apache.poi:poi-ooxml:5.2.5`).
3. Run on an Android 8.0+ (API 26+) device or emulator.
