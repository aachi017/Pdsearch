package com.example.salesquotation.ui

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.salesquotation.model.InventoryItem
import com.example.salesquotation.model.QuoteHeader
import com.example.salesquotation.model.QuoteLineItem
import com.example.salesquotation.util.QuotePdfGenerator
import com.example.salesquotation.viewmodel.QuotationViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalesQuotationApp(vm: QuotationViewModel = viewModel()) {
    val context = LocalContext.current
    val filteredItems by vm.filteredItems.collectAsState()
    val searchQuery by vm.searchQuery.collectAsState()
    val quoteItems by vm.quoteItems.collectAsState()
    val quoteHeader by vm.quoteHeader.collectAsState()
    val sourceLabel by vm.sourceLabel.collectAsState()
    val errorMessage by vm.errorMessage.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }

    val excelPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            var name: String? = null
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    name = cursor.getString(idx)
                }
            }
            vm.loadExcelFromUri(uri, name)
        }
    }

    val qtyBySku = remember(quoteItems) {
        quoteItems.associate { it.item.sku to it.quantity }
    }
    val totalCount = quoteItems.sumOf { it.quantity }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Sales Quotation", fontWeight = FontWeight.Bold)
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        excelPicker.launch(
                            arrayOf(
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                "application/vnd.ms-excel"
                            )
                        )
                    }) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Load Excel")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Inventory2, contentDescription = null) },
                    label = { Text("Inventory (${filteredItems.size})") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (totalCount > 0) {
                                    Badge { Text(totalCount.toString()) }
                                }
                            }
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null)
                        }
                    },
                    label = { Text("Prepare Quote") }
                )
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            errorMessage?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ),
                    modifier = Modifier.fillMaxWidth().padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = msg,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = vm::dismissError) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss")
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                InventoryTab(
                    items = filteredItems,
                    searchQuery = searchQuery,
                    onSearchChange = vm::updateSearchQuery,
                    qtyBySku = qtyBySku,
                    onAdd = vm::addOrIncrementItem,
                    onDecrement = vm::decrementOrRemoveItem
                )
            } else {
                QuoteTab(
                    header = quoteHeader,
                    items = quoteItems,
                    onCustomerChange = vm::updateCustomerName,
                    onQuoteRefChange = vm::updateQuoteRef,
                    onQuoteDateChange = vm::updateQuoteDate,
                    onVatChange = vm::updateVatPercent,
                    onNotesChange = vm::updateNotes,
                    onIncrement = { line -> vm.addOrIncrementItem(line.item) },
                    onDecrement = { line -> vm.decrementOrRemoveItem(line.item.sku) },
                    onClear = vm::clearQuote,
                    onShareText = {
                        val text = buildShareText(quoteHeader, quoteItems)
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Quotation ${quoteHeader.quoteRef}")
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Quotation"))
                    },
                    onSharePdf = {
                        val file = QuotePdfGenerator.generatePdf(context, quoteHeader, quoteItems)
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file
                        )
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share Quote PDF"))
                    }
                )
            }
        }
    }
}

@Composable
private fun InventoryTab(
    items: List<InventoryItem>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    qtyBySku: Map<String, Int>,
    onAdd: (InventoryItem) -> Unit,
    onDecrement: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            placeholder = { Text("Search by item name, SKU, or category...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true
        )

        if (items.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No matching inventory items", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items, key = { it.sku }) { item ->
                    val qty = qtyBySku[item.sku] ?: 0
                    InventoryItemCard(
                        item = item,
                        selectedQty = qty,
                        onAdd = { onAdd(item) },
                        onDecrement = { onDecrement(item.sku) }
                    )
                }
            }
        }
    }
}

@Composable
private fun InventoryItemCard(
    item: InventoryItem,
    selectedQty: Int,
    onAdd: () -> Unit,
    onDecrement: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(item.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "SKU: ${item.sku}  •  ${item.category}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = String.format(Locale.US, "SAR %.2f / %s  •  Stock: %d", item.unitPrice, item.unit, item.stock),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (selectedQty == 0) {
                FilledTonalButton(onClick = onAdd) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDecrement) {
                        Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Decrease")
                    }
                    Text(
                        text = selectedQty.toString(),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    IconButton(onClick = onAdd) {
                        Icon(Icons.Default.AddCircleOutline, contentDescription = "Increase")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuoteTab(
    header: QuoteHeader,
    items: List<QuoteLineItem>,
    onCustomerChange: (String) -> Unit,
    onQuoteRefChange: (String) -> Unit,
    onQuoteDateChange: (Long) -> Unit,
    onVatChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onIncrement: (QuoteLineItem) -> Unit,
    onDecrement: (QuoteLineItem) -> Unit,
    onClear: () -> Unit,
    onShareText: () -> Unit,
    onSharePdf: () -> Unit
) {
    var showDatePicker by remember { mutableStateOf(false) }
    var vatText by remember(header.vatPercent) {
        mutableStateOf(if (header.vatPercent == header.vatPercent.toLong().toDouble()) header.vatPercent.toLong().toString() else header.vatPercent.toString())
    }

    val dateFormatted = remember(header.quoteDateMillis) {
        SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(header.quoteDateMillis))
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = header.quoteDateMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let(onQuoteDateChange)
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    val subtotal = items.sumOf { it.lineTotal }
    val vatAmount = subtotal * (header.vatPercent / 100.0)
    val grandTotal = subtotal + vatAmount

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Quotation Details", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = header.customerName,
                        onValueChange = onCustomerChange,
                        label = { Text("Customer Name") },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = header.quoteRef,
                            onValueChange = onQuoteRefChange,
                            label = { Text("Quote Ref") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier.height(56.dp)
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(dateFormatted)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = vatText,
                            onValueChange = {
                                vatText = it
                                onVatChange(it)
                            },
                            label = { Text("VAT %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.width(100.dp),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = header.notes,
                            onValueChange = onNotesChange,
                            label = { Text("Notes / Terms (Optional)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }
            }
        }

        if (items.isEmpty()) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No items added yet. Go to Inventory tab to add items.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(items, key = { it.item.sku }) { line ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(line.item.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                String.format(
                                    Locale.US,
                                    "%s  •  SAR %.2f x %d = SAR %.2f",
                                    line.item.sku,
                                    line.item.unitPrice,
                                    line.quantity,
                                    line.lineTotal
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDecrement(line) }) {
                            Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Decrease")
                        }
                        Text(line.quantity.toString(), fontWeight = FontWeight.Bold)
                        IconButton(onClick = { onIncrement(line) }) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = "Increase")
                        }
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SummaryRow("Subtotal", subtotal)
                        SummaryRow("VAT (${header.vatPercent}%)", vatAmount)
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        SummaryRow("Grand Total", grandTotal, bold = true)
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onClear, modifier = Modifier.weight(1f)) {
                        Text("Clear")
                    }
                    FilledTonalButton(onClick = onShareText, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Text")
                    }
                    Button(onClick = onSharePdf, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF")
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, amount: Double, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(
            String.format(Locale.US, "SAR %.2f", amount),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
        )
    }
}

private fun buildShareText(header: QuoteHeader, items: List<QuoteLineItem>): String {
    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(header.quoteDateMillis))
    val subtotal = items.sumOf { it.lineTotal }
    val vat = subtotal * (header.vatPercent / 100.0)
    val total = subtotal + vat

    return buildString {
        appendLine("SALES QUOTATION")
        appendLine("Quote Ref: ${header.quoteRef}")
        appendLine("Date: $dateStr")
        appendLine("Customer: ${header.customerName.ifBlank { "Walk-in Customer" }}")
        appendLine("--------------------------------")
        items.forEach { line ->
            appendLine("${line.item.name} (${line.item.sku})")
            appendLine(String.format(Locale.US, "  %d %s x SAR %.2f = SAR %.2f", line.quantity, line.item.unit, line.item.unitPrice, line.lineTotal))
        }
        appendLine("--------------------------------")
        appendLine(String.format(Locale.US, "Subtotal: SAR %.2f", subtotal))
        appendLine(String.format(Locale.US, "VAT (%.1f%%): SAR %.2f", header.vatPercent, vat))
        appendLine(String.format(Locale.US, "Grand Total: SAR %.2f", total))
        if (header.notes.isNotBlank()) {
            appendLine("Notes: ${header.notes}")
        }
    }
}
