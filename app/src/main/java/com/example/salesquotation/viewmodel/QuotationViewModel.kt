package com.example.salesquotation.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.salesquotation.data.ExcelInventoryReader
import com.example.salesquotation.model.InventoryItem
import com.example.salesquotation.model.QuoteHeader
import com.example.salesquotation.model.QuoteLineItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class QuotationViewModel(application: Application) : AndroidViewModel(application) {

    private val _allItems = MutableStateFlow<List<InventoryItem>>(emptyList())
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sourceLabel = MutableStateFlow("Sample Inventory (assets)")
    val sourceLabel: StateFlow<String> = _sourceLabel.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _quoteItems = MutableStateFlow<Map<String, QuoteLineItem>>(emptyMap())
    val quoteItems: StateFlow<List<QuoteLineItem>> = _quoteItems
        .combine(MutableStateFlow(Unit)) { map, _ -> map.values.toList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _quoteHeader = MutableStateFlow(
        QuoteHeader(quoteRef = defaultQuoteRef())
    )
    val quoteHeader: StateFlow<QuoteHeader> = _quoteHeader.asStateFlow()

    val filteredItems: StateFlow<List<InventoryItem>> = combine(
        _allItems,
        _searchQuery
    ) { items, query ->
        val q = query.trim().lowercase()
        if (q.isEmpty()) items
        else items.filter {
            it.name.lowercase().contains(q) ||
                it.sku.lowercase().contains(q) ||
                it.category.lowercase().contains(q)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        loadSampleInventory()
    }

    fun loadSampleInventory() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                getApplication<Application>().assets.open("sample_inventory.xlsx").use { stream ->
                    _allItems.value = ExcelInventoryReader.readFromStream(stream)
                    _sourceLabel.value = "sample_inventory.xlsx (Built-in)"
                    _errorMessage.value = null
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to load sample Excel: ${e.message}"
            }
        }
    }

    fun loadExcelFromUri(uri: Uri, displayName: String?) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val resolver = getApplication<Application>().contentResolver
                resolver.openInputStream(uri)?.use { stream ->
                    val parsed = ExcelInventoryReader.readFromStream(stream)
                    if (parsed.isEmpty()) {
                        _errorMessage.value = "No inventory rows found in selected Excel file."
                    } else {
                        _allItems.value = parsed
                        _sourceLabel.value = displayName ?: "Custom Excel File"
                        _errorMessage.value = null
                    }
                } ?: run {
                    _errorMessage.value = "Unable to open selected file."
                }
            } catch (e: Exception) {
                _errorMessage.value = "Error reading Excel: ${e.message}"
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun addOrIncrementItem(item: InventoryItem) {
        val current = _quoteItems.value.toMutableMap()
        val existing = current[item.sku]
        val nextQty = (existing?.quantity ?: 0) + 1
        current[item.sku] = QuoteLineItem(item = item, quantity = nextQty)
        _quoteItems.value = current
    }

    fun decrementOrRemoveItem(sku: String) {
        val current = _quoteItems.value.toMutableMap()
        val existing = current[sku] ?: return
        if (existing.quantity <= 1) {
            current.remove(sku)
        } else {
            current[sku] = existing.copy(quantity = existing.quantity - 1)
        }
        _quoteItems.value = current
    }

    fun setItemQuantity(sku: String, qty: Int) {
        val current = _quoteItems.value.toMutableMap()
        val existing = current[sku] ?: return
        if (qty <= 0) {
            current.remove(sku)
        } else {
            current[sku] = existing.copy(quantity = qty)
        }
        _quoteItems.value = current
    }

    fun clearQuote() {
        _quoteItems.value = emptyMap()
        _quoteHeader.value = QuoteHeader(quoteRef = defaultQuoteRef())
    }

    fun updateCustomerName(name: String) {
        _quoteHeader.value = _quoteHeader.value.copy(customerName = name)
    }

    fun updateQuoteRef(ref: String) {
        _quoteHeader.value = _quoteHeader.value.copy(quoteRef = ref)
    }

    fun updateQuoteDate(millis: Long) {
        _quoteHeader.value = _quoteHeader.value.copy(quoteDateMillis = millis)
    }

    fun updateVatPercent(vat: String) {
        val parsed = vat.toDoubleOrNull() ?: 0.0
        _quoteHeader.value = _quoteHeader.value.copy(vatPercent = parsed.coerceIn(0.0, 100.0))
    }

    fun updateNotes(notes: String) {
        _quoteHeader.value = _quoteHeader.value.copy(notes = notes)
    }

    fun dismissError() {
        _errorMessage.value = null
    }

    companion object {
        fun defaultQuoteRef(): String {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
            return "QT-$stamp"
        }
    }
}
