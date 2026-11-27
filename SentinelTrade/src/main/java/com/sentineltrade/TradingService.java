package com.sentineltrade;

import com.sentineltrade.Model.AuditEvent;
import com.sentineltrade.Model.BrokerResult;
import com.sentineltrade.Model.Investor;
import com.sentineltrade.Model.Order;
import com.sentineltrade.Model.OrderSide;
import com.sentineltrade.Model.OrderStatus;
import com.sentineltrade.Model.OrderType;
import com.sentineltrade.Model.PositionView;
import com.sentineltrade.Model.Quote;
import com.sentineltrade.Model.RiskLimits;
import com.sentineltrade.Model.WalletView;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class TradingService {
    private static final ZoneId MARKET_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final long IDEMPOTENCY_WINDOW_SECONDS = 3_600;
    private static final long MAX_QUOTE_AGE_SECONDS = 5;

    private final TradingStore store;
    private final QuoteProvider quoteProvider;
    private final ExchangeGateway exchangeGateway;
    private final NotificationSender notificationSender;
    private final Clock clock;

    public TradingService(TradingStore store, QuoteProvider quoteProvider, ExchangeGateway exchangeGateway,
                          NotificationSender notificationSender, Clock clock) {
        this.store = Objects.requireNonNull(store);
        this.quoteProvider = Objects.requireNonNull(quoteProvider);
        this.exchangeGateway = Objects.requireNonNull(exchangeGateway);
        this.notificationSender = Objects.requireNonNull(notificationSender);
        this.clock = Objects.requireNonNull(clock);
    }

    synchronized Investor registerInvestor(String name, String email, BigDecimal initialBalance) {
        Investor investor = new Investor(UUID.randomUUID().toString(), name, email);
        store.addInvestor(investor, initialBalance);
        audit(investor.id(), "INVESTOR_CREATED", "success", null);
        return investor;
    }

    synchronized void setLimits(String investorId, BigDecimal perOrder, BigDecimal dailyExposure) {
        requireInvestor(investorId);
        store.setLimits(investorId, new RiskLimits(money(perOrder), money(dailyExposure)));
        audit(investorId, "LIMITS_CHANGED", "success", null);
    }

    RiskLimits limits(String investorId) {
        requireInvestor(investorId);
        RiskLimits limits = store.limits(investorId);
        if (limits == null) {
            throw new IllegalArgumentException("Limites não configurados");
        }
        return limits;
    }

    WalletView wallet(String investorId) {
        requireInvestor(investorId);
        Map<String, PositionView> positions = store.positions(investorId).entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(
                        Map.Entry::getKey,
                        entry -> {
                            Quote quote = quoteProvider.findQuote(entry.getKey());
                            BigDecimal currentPrice = quote == null ? entry.getValue().averagePrice() : quote.price();
                            BigDecimal estimatedValue = currentPrice.multiply(
                                    BigDecimal.valueOf(entry.getValue().quantity()));
                            return new PositionView(entry.getValue().quantity(), entry.getValue().averagePrice(),
                                    currentPrice, money(estimatedValue));
                        }));
        return new WalletView(store.availableBalance(investorId), positions);
    }

    List<Quote> quotes() {
        return List.copyOf(quoteProvider.allQuotes());
    }

    synchronized Order submitOrder(String investorId, OrderSide side, OrderType type, String symbol,
                                          int quantity, BigDecimal limitPrice, String idempotencyKey) {
        Investor investor = requireInvestor(investorId);
        Objects.requireNonNull(side, "side");
        Objects.requireNonNull(type, "type");
        String normalizedSymbol = normalizeSymbol(symbol);
        validateIdempotencyKey(idempotencyKey);
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantidade deve ser um número inteiro positivo");
        }
        if (type == OrderType.LIMIT && (limitPrice == null || limitPrice.signum() <= 0)) {
            throw new IllegalArgumentException("Ordem limitada precisa de um preço positivo");
        }
        if (type == OrderType.MARKET && limitPrice != null) {
            throw new IllegalArgumentException("Ordem a mercado não aceita preço limite");
        }

        Instant now = clock.instant();
        Order duplicate = findRecentOrder(investorId, idempotencyKey, now);
        if (duplicate != null) {
            return duplicate;
        }
        if (!exchangeGateway.isAvailable()) {
            notificationSender.send(investor.id(), "Bolsa indisponível; a ordem não foi aceita.");
            audit(investorId, "ORDER_NOT_ACCEPTED", "Bolsa indisponível", null);
            throw new IllegalStateException("Bolsa indisponível; tente novamente mais tarde");
        }

        Quote quote = quoteProvider.findQuote(normalizedSymbol);
        if (quote == null) {
            throw new IllegalArgumentException("Ativo não encontrado");
        }
        BigDecimal unitPrice = money(type == OrderType.LIMIT ? limitPrice : quote.price());
        if (unitPrice.signum() <= 0) {
            throw new IllegalArgumentException("Preço da ordem deve ser positivo após arredondamento");
        }
        Order order = new Order(UUID.randomUUID().toString(), investorId, side, type, normalizedSymbol,
                quantity, unitPrice, idempotencyKey, now);
        store.addOrder(order);
        audit(investorId, "ORDER_CREATED", "success", order.id());

        String rejection = validationFailure(order, quote, now);
        if (rejection != null) {
            order.setReason(rejection);
            transition(order, OrderStatus.REJECTED, "ORDER_REJECTED", rejection);
            notificationSender.send(investor.id(), "Ordem rejeitada: " + rejection);
            return order;
        }

        transition(order, OrderStatus.VALIDATED, "ORDER_VALIDATED", "success");
        if (side == OrderSide.BUY) {
            store.reserveCash(investorId, order.id(), order.totalValue());
        } else {
            store.reserveShares(investorId, order.id(), normalizedSymbol, quantity);
        }
        transition(order, OrderStatus.SENT, "ORDER_SENT", "success");

        boolean accepted;
        try {
            accepted = exchangeGateway.send(order);
        } catch (RuntimeException exception) {
            System.err.println("Falha na corretora simulada para ordem " + order.id());
            accepted = false;
        }
        if (!accepted) {
            order.setReason("falha ao enviar ordem à corretora simulada");
            transition(order, OrderStatus.FAILED, "ORDER_FAILED", order.reason());
            store.releaseReservation(order);
            notificationSender.send(investor.id(), "Ordem falhou: " + order.reason());
        }
        return order;
    }

    synchronized Order cancelOrder(String investorId, String orderId) {
        Order order = requireOwnedOrder(investorId, orderId);
        if (order.status() != OrderStatus.VALIDATED && order.status() != OrderStatus.SENT) {
            throw new IllegalStateException("A ordem não pode mais ser cancelada");
        }
        transition(order, OrderStatus.CANCELLED, "ORDER_CANCELLED", "cancelada pelo investidor");
        store.releaseReservation(order);
        order.setReason("cancelada pelo investidor");
        notificationSender.send(investorId, "Ordem cancelada: " + order.id());
        return order;
    }

    synchronized Order completeOrder(String investorId, String orderId) {
        Order order = requireOwnedOrder(investorId, orderId);
        if (order.status() != OrderStatus.SENT) {
            throw new IllegalStateException("Somente ordens enviadas podem ser executadas");
        }
        store.settle(order);
        transition(order, OrderStatus.EXECUTED, "ORDER_EXECUTED", "success");
        notificationSender.send(investorId, "Ordem executada: " + order.id());
        return order;
    }

    synchronized Order completeOrderFromBroker(String orderId) {
        return completeOrderFromBroker(orderId, BrokerResult.EXECUTED);
    }

    synchronized Order completeOrderFromBroker(String orderId, BrokerResult result) {
        Objects.requireNonNull(result, "result");
        Order order = store.order(orderId);
        if (order == null) {
            throw new IllegalArgumentException("Ordem não encontrada");
        }
        if (result == BrokerResult.EXECUTED) {
            return completeOrder(order.investorId(), orderId);
        }
        if (order.status() != OrderStatus.SENT) {
            throw new IllegalStateException("Somente ordens enviadas podem receber resultado da corretora");
        }

        OrderStatus finalStatus = result == BrokerResult.REJECTED
                ? OrderStatus.REJECTED : OrderStatus.FAILED;
        String reason = result == BrokerResult.REJECTED
                ? "ordem rejeitada pela corretora simulada"
                : "falha informada pela corretora simulada";
        order.setReason(reason);
        transition(order, finalStatus,
                result == BrokerResult.REJECTED ? "ORDER_REJECTED_BY_BROKER" : "ORDER_FAILED",
                reason);
        store.releaseReservation(order);
        notificationSender.send(order.investorId(), "Ordem " + result.name().toLowerCase(Locale.ROOT)
                + ": " + reason);
        return order;
    }

    List<Order> history(String investorId) {
        requireInvestor(investorId);
        return store.ordersFor(investorId);
    }

    Order orderStatus(String investorId, String orderId) {
        return requireOwnedOrder(investorId, orderId);
    }

    List<Order> ordersForRiskReview() {
        return store.allOrders().stream()
                .filter(order -> order.status() == OrderStatus.REJECTED || order.status() == OrderStatus.FAILED)
                .toList();
    }

    List<AuditEvent> auditEvents() {
        return store.auditEvents();
    }

    void registerAsset(Quote quote) {
        quoteProvider.registerQuote(quote);
    }

    void recordAudit(String userId, String action, String result) {
        audit(userId, action, result, null);
    }

    private String validationFailure(Order order, Quote quote, Instant now) {
        if (!isMarketOpen(now)) {
            return "mercado fechado";
        }
        if (quote.receivedAt().isAfter(now)
                || quote.receivedAt().plusSeconds(MAX_QUOTE_AGE_SECONDS).isBefore(now)) {
            return "cotação desatualizada";
        }
        RiskLimits limits = store.limits(order.investorId());
        if (limits == null) {
            return "limite não configurado";
        }
        BigDecimal value = order.totalValue();
        if (value.compareTo(limits.perOrder()) > 0
                || dailyExposure(order.investorId(), now, order.id()).add(value)
                .compareTo(limits.dailyExposure()) > 0) {
            return "limite excedido";
        }
        if (order.side() == OrderSide.BUY && store.availableBalance(order.investorId()).compareTo(value) < 0) {
            return "saldo insuficiente";
        }
        if (order.side() == OrderSide.SELL
                && store.availableShares(order.investorId(), order.symbol()) < order.quantity()) {
            return "posição insuficiente";
        }
        return null;
    }

    private BigDecimal dailyExposure(String investorId, Instant now, String excludedOrderId) {
        LocalDate today = now.atZone(MARKET_ZONE).toLocalDate();
        return store.ordersFor(investorId).stream()
                .filter(order -> !order.id().equals(excludedOrderId))
                .filter(order -> order.createdAt().atZone(MARKET_ZONE).toLocalDate().equals(today))
                .filter(order -> order.status() != OrderStatus.REJECTED
                        && order.status() != OrderStatus.CANCELLED
                        && order.status() != OrderStatus.FAILED)
                .map(Order::totalValue)
                .reduce(ZERO, BigDecimal::add);
    }

    private Order findRecentOrder(String investorId, String key, Instant now) {
        Instant earliest = now.minusSeconds(IDEMPOTENCY_WINDOW_SECONDS);
        for (Order order : store.allOrders()) {
            if (order.idempotencyKey().equals(key) && !order.createdAt().isBefore(earliest)) {
                if (!order.investorId().equals(investorId)) {
                    throw new IllegalArgumentException("Chave de idempotência já utilizada");
                }
                return order;
            }
        }
        return null;
    }

    private Investor requireInvestor(String investorId) {
        Investor investor = store.investor(investorId);
        if (investor == null) {
            throw new IllegalArgumentException("Investidor não encontrado");
        }
        return investor;
    }

    private Order requireOwnedOrder(String investorId, String orderId) {
        requireInvestor(investorId);
        Order order = store.order(orderId);
        if (order == null || !order.investorId().equals(investorId)) {
            throw new IllegalArgumentException("Ordem não encontrada");
        }
        return order;
    }

    private void audit(String investorId, String action, String result, String orderId) {
        store.addAuditEvent(new AuditEvent(clock.instant(), investorId, action, result, orderId));
    }

    private void transition(Order order, OrderStatus next, String action, String result) {
        order.transitionTo(next);
        audit(order.investorId(), action, result, order.id());
    }

    private static boolean isMarketOpen(Instant instant) {
        var local = instant.atZone(MARKET_ZONE);
        DayOfWeek day = local.getDayOfWeek();
        LocalTime time = local.toLocalTime();
        return day != DayOfWeek.SATURDAY && day != DayOfWeek.SUNDAY
                && !time.isBefore(LocalTime.of(10, 0))
                && time.isBefore(LocalTime.of(17, 0));
    }

    private static String normalizeSymbol(String symbol) {
        if (symbol == null) {
            throw new IllegalArgumentException("Código do ativo obrigatório");
        }
        String normalized = symbol.trim().toUpperCase(Locale.ROOT);
        if (!normalized.matches("^[A-Z0-9]{3,10}$")) {
            throw new IllegalArgumentException("Código do ativo inválido");
        }
        return normalized;
    }

    private static void validateIdempotencyKey(String key) {
        if (key == null || !key.matches("^[A-Za-z0-9_-]{1,64}$")) {
            throw new IllegalArgumentException("Chave de idempotência inválida");
        }
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    public interface QuoteProvider {
        Quote findQuote(String symbol);

        List<Quote> allQuotes();

        default void registerQuote(Quote quote) {
            throw new UnsupportedOperationException("Este provedor de cotações não permite alterações");
        }
    }

    public interface ExchangeGateway {
        boolean isAvailable();

        boolean send(Order order);
    }

    public interface NotificationSender {
        void send(String investorId, String message);
    }
}
