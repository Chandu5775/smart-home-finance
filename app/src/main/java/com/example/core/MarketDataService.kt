package com.example.core

data class StockQuote(
    val symbol: String,
    val companyName: String,
    val exchange: String,
    val latestPriceMinor: Long,
    val changeMinor: Long,
    val changeBps: Long,
    val timestampMillis: Long,
    val isDelayed: Boolean,
    val isDemoData: Boolean,
    val providerLabel: String
)

data class MarketFeedStatus(
    val isConfigured: Boolean,
    val demoModeEnabled: Boolean,
    val statusMessage: String
)

/**
 * Market data service interface so an authorized NSE/BSE data provider can be plugged in
 * without fabricating live quotes or mixing demo quotes with real portfolio records.
 */
interface StockMarketDataService {
    fun getStatus(demoModeEnabled: Boolean): MarketFeedStatus
    suspend fun searchStocks(query: String, exchangeFilter: String?, demoModeEnabled: Boolean): List<StockQuote>
    suspend fun getQuote(symbol: String, exchange: String, demoModeEnabled: Boolean): StockQuote?
}

class DefaultStockMarketDataService : StockMarketDataService {

    // Clearly labeled development/demo catalog only used when Demo Market Mode is explicitly toggled ON.
    private val demoCatalog = listOf(
        StockQuote("RELIANCE", "Reliance Industries Ltd", "NSE", 294850L, 3120L, 107L, System.currentTimeMillis(), true, true, "DEMO MODE (Simulated Delayed Feed)"),
        StockQuote("TCS", "Tata Consultancy Services", "NSE", 412400L, -2450L, -59L, System.currentTimeMillis(), true, true, "DEMO MODE (Simulated Delayed Feed)"),
        StockQuote("HDFCBANK", "HDFC Bank Ltd", "NSE", 174200L, 1850L, 107L, System.currentTimeMillis(), true, true, "DEMO MODE (Simulated Delayed Feed)"),
        StockQuote("INFY", "Infosys Ltd", "NSE", 186900L, 2140L, 116L, System.currentTimeMillis(), true, true, "DEMO MODE (Simulated Delayed Feed)"),
        StockQuote("ICICIBANK", "ICICI Bank Ltd", "BSE", 129500L, 980L, 76L, System.currentTimeMillis(), true, true, "DEMO MODE (Simulated Delayed Feed)"),
        StockQuote("ITC", "ITC Ltd", "BSE", 47850L, -310L, -64L, System.currentTimeMillis(), true, true, "DEMO MODE (Simulated Delayed Feed)"),
        StockQuote("SBIN", "State Bank of India", "NSE", 83400L, 1120L, 136L, System.currentTimeMillis(), true, true, "DEMO MODE (Simulated Delayed Feed)"),
        StockQuote("BHARTIARTL", "Bharti Airtel Ltd", "NSE", 162100L, 2400L, 150L, System.currentTimeMillis(), true, true, "DEMO MODE (Simulated Delayed Feed)")
    )

    override fun getStatus(demoModeEnabled: Boolean): MarketFeedStatus {
        return if (demoModeEnabled) {
            MarketFeedStatus(
                isConfigured = false,
                demoModeEnabled = true,
                statusMessage = "Demo Market Mode Active — simulated NSE/BSE quotes are isolated from live portfolios."
            )
        } else {
            MarketFeedStatus(
                isConfigured = false,
                demoModeEnabled = false,
                statusMessage = "Live NSE/BSE feed not configured. Record real transactions manually or enable clearly labeled Demo Mode."
            )
        }
    }

    override suspend fun searchStocks(
        query: String,
        exchangeFilter: String?,
        demoModeEnabled: Boolean
    ): List<StockQuote> {
        if (!demoModeEnabled) return emptyList()
        val q = query.trim().uppercase()
        return demoCatalog.filter { quote ->
            val matchesExchange = exchangeFilter.isNullOrBlank() || exchangeFilter == "ALL" || quote.exchange == exchangeFilter
            val matchesQuery = q.isEmpty() || quote.symbol.contains(q) || quote.companyName.uppercase().contains(q)
            matchesExchange && matchesQuery
        }
    }

    override suspend fun getQuote(symbol: String, exchange: String, demoModeEnabled: Boolean): StockQuote? {
        if (!demoModeEnabled) return null
        return demoCatalog.firstOrNull {
            it.symbol.equals(symbol, ignoreCase = true) && it.exchange.equals(exchange, ignoreCase = true)
        } ?: demoCatalog.firstOrNull { it.symbol.equals(symbol, ignoreCase = true) }
    }
}
