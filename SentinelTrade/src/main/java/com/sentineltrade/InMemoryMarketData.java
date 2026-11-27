package com.sentineltrade;

import com.sentineltrade.Model.Quote;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

final class InMemoryMarketData implements TradingService.QuoteProvider {
    private final Map<String, Quote> quotes = new ConcurrentHashMap<>();

    @Override
    public Quote findQuote(String symbol) {
        return quotes.get(symbol);
    }

    @Override
    public List<Quote> allQuotes() {
        return quotes.values().stream()
                .sorted(java.util.Comparator.comparing(Quote::symbol))
                .toList();
    }

    @Override
    public void registerQuote(Quote quote) {
        quotes.put(quote.symbol(), quote);
    }
}
