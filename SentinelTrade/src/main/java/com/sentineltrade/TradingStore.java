package com.sentineltrade;

import com.sentineltrade.Model.AuditEvent;
import com.sentineltrade.Model.Investor;
import com.sentineltrade.Model.Order;
import com.sentineltrade.Model.RiskLimits;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class TradingStore {
    private final Map<String, Investor> investors = new HashMap<>();
    private final Map<String, Wallet> wallets = new HashMap<>();
    private final Map<String, RiskLimits> limits = new HashMap<>();
    private final Map<String, Order> orders = new HashMap<>();
    private final List<AuditEvent> auditEvents = new ArrayList<>();

    synchronized void addInvestor(Investor investor, BigDecimal initialBalance) {
        if (initialBalance.signum() < 0) {
            throw new IllegalArgumentException("Saldo inicial não pode ser negativo");
        }
        if (investors.values().stream().anyMatch(existing ->
                existing.email().equalsIgnoreCase(investor.email()))) {
            throw new IllegalArgumentException("E-mail já cadastrado");
        }
        investors.put(investor.id(), investor);
        wallets.put(investor.id(), new Wallet(initialBalance));
    }

    synchronized Investor investor(String investorId) {
        return investors.get(investorId);
    }

    synchronized void setLimits(String investorId, RiskLimits riskLimits) {
        requireWallet(investorId);
        limits.put(investorId, riskLimits);
    }

    synchronized RiskLimits limits(String investorId) {
        return limits.get(investorId);
    }

    synchronized Map<String, Holding> positions(String investorId) {
        return requireWallet(investorId).holdingView();
    }

    synchronized BigDecimal availableBalance(String investorId) {
        return requireWallet(investorId).availableBalance;
    }

    synchronized int availableShares(String investorId, String symbol) {
        return requireWallet(investorId).availableShares(symbol);
    }

    synchronized void addInitialPosition(String investorId, String symbol, int quantity,
                                         BigDecimal averagePrice) {
        if (quantity <= 0 || averagePrice.signum() <= 0) {
            throw new IllegalArgumentException("Quantidade deve ser positiva");
        }
        requireWallet(investorId).positions.put(symbol, new Holding(quantity, averagePrice));
    }

    synchronized void reserveCash(String investorId, String orderId, BigDecimal amount) {
        Wallet wallet = requireWallet(investorId);
        if (amount.signum() <= 0 || wallet.availableBalance.compareTo(amount) < 0) {
            throw new IllegalStateException("Saldo insuficiente para reservar a ordem");
        }
        wallet.availableBalance = wallet.availableBalance.subtract(amount);
        wallet.reservedCash.put(orderId, amount);
    }

    synchronized void reserveShares(String investorId, String orderId, String symbol, int quantity) {
        Wallet wallet = requireWallet(investorId);
        if (quantity <= 0 || wallet.availableShares(symbol) < quantity) {
            throw new IllegalStateException("Posição insuficiente para reservar a ordem");
        }
        wallet.reservedShares.put(orderId, new PositionReservation(symbol, quantity));
    }

    synchronized void releaseReservation(Order order) {
        Wallet wallet = requireWallet(order.investorId());
        if (order.side() == Model.OrderSide.BUY) {
            BigDecimal amount = wallet.reservedCash.remove(order.id());
            if (amount != null) {
                wallet.availableBalance = wallet.availableBalance.add(amount);
            }
        } else {
            wallet.reservedShares.remove(order.id());
        }
    }

    synchronized void settle(Order order) {
        Wallet wallet = requireWallet(order.investorId());
        if (order.side() == Model.OrderSide.BUY) {
            if (wallet.reservedCash.remove(order.id()) == null) {
                throw new IllegalStateException("Reserva da ordem não encontrada");
            }
            Holding current = wallet.positions.get(order.symbol());
            int currentQuantity = current == null ? 0 : current.quantity();
            BigDecimal currentValue = current == null ? BigDecimal.ZERO
                    : current.averagePrice().multiply(BigDecimal.valueOf(currentQuantity));
            BigDecimal newValue = order.unitPrice().multiply(BigDecimal.valueOf(order.quantity()));
            BigDecimal averagePrice = currentValue.add(newValue)
                    .divide(BigDecimal.valueOf(currentQuantity + order.quantity()), 2, RoundingMode.HALF_UP);
            wallet.positions.put(order.symbol(), new Holding(currentQuantity + order.quantity(), averagePrice));
        } else {
            PositionReservation reservation = wallet.reservedShares.remove(order.id());
            if (reservation == null) {
                throw new IllegalStateException("Reserva da ordem não encontrada");
            }
            Holding current = wallet.positions.get(order.symbol());
            if (current == null || current.quantity() < order.quantity()) {
                throw new IllegalStateException("Posição insuficiente para liquidar a ordem");
            }
            int remaining = current.quantity() - order.quantity();
            if (remaining == 0) {
                wallet.positions.remove(order.symbol());
            } else {
                wallet.positions.put(order.symbol(), new Holding(remaining, current.averagePrice()));
            }
            wallet.availableBalance = wallet.availableBalance.add(order.totalValue());
        }
    }

    synchronized void addOrder(Order order) {
        orders.put(order.id(), order);
    }

    synchronized Order order(String orderId) {
        return orders.get(orderId);
    }

    synchronized List<Order> ordersFor(String investorId) {
        return orders.values().stream()
                .filter(order -> order.investorId().equals(investorId))
                .toList();
    }

    synchronized List<Order> allOrders() {
        return List.copyOf(orders.values());
    }

    synchronized void addAuditEvent(AuditEvent event) {
        auditEvents.add(event);
    }

    synchronized List<AuditEvent> auditEvents() {
        return List.copyOf(auditEvents);
    }

    private Wallet requireWallet(String investorId) {
        Wallet wallet = wallets.get(investorId);
        if (wallet == null) {
            throw new IllegalArgumentException("Investidor não encontrado");
        }
        return wallet;
    }

    private static final class Wallet {
        private BigDecimal availableBalance;
        private final Map<String, Holding> positions = new HashMap<>();
        private final Map<String, BigDecimal> reservedCash = new HashMap<>();
        private final Map<String, PositionReservation> reservedShares = new HashMap<>();

        private Wallet(BigDecimal initialBalance) {
            availableBalance = initialBalance;
        }

        private int availableShares(String symbol) {
            Holding holding = positions.get(symbol);
            int total = holding == null ? 0 : holding.quantity();
            int reserved = reservedShares.values().stream()
                    .filter(item -> item.symbol().equals(symbol))
                    .mapToInt(PositionReservation::quantity)
                    .sum();
            return total - reserved;
        }

        private Map<String, Holding> holdingView() {
            return Map.copyOf(positions);
        }
    }

    public record Holding(int quantity, BigDecimal averagePrice) {
    }

    private record PositionReservation(String symbol, int quantity) {
    }
}
