package com.sentineltrade;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class Model {
    private Model() {
    }

    public enum AssetType {
        STOCK,
        ETF,
        REAL_ESTATE_FUND
    }

    public enum OrderSide {
        BUY,
        SELL
    }

    public enum OrderType {
        MARKET,
        LIMIT
    }

    public enum OrderStatus {
        CREATED,
        VALIDATED,
        SENT,
        EXECUTED,
        REJECTED,
        CANCELLED,
        FAILED
    }

    public enum BrokerResult {
        EXECUTED,
        REJECTED,
        FAILED
    }

    public enum UserRole {
        INVESTOR,
        ADMINISTRATOR,
        RISK_ANALYST,
        AUDITOR,
        SIMULATED_BROKER
    }

    public record Investor(String id, String name, String email) {
        public Investor {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(email, "email");
            name = name.trim();
            email = email.trim().toLowerCase(Locale.ROOT);
            if (name.isEmpty() || name.length() > 100) {
                throw new IllegalArgumentException("Nome inválido");
            }
            if (!email.matches("^[A-Za-z0-9._%+-]{1,64}@[A-Za-z0-9.-]{1,190}\\.[A-Za-z]{2,}$")) {
                throw new IllegalArgumentException("E-mail inválido");
            }
        }
    }

    public record Quote(String symbol, AssetType type, BigDecimal price, Instant receivedAt,
                        BigDecimal variationPercent) {
        public Quote(String symbol, AssetType type, BigDecimal price, Instant receivedAt) {
            this(symbol, type, price, receivedAt, BigDecimal.ZERO);
        }

        public Quote {
            Objects.requireNonNull(symbol, "symbol");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(price, "price");
            Objects.requireNonNull(receivedAt, "receivedAt");
            Objects.requireNonNull(variationPercent, "variationPercent");
            if (!symbol.matches("^[A-Z0-9]{3,10}$") || price.signum() <= 0
                    || variationPercent.abs().compareTo(new BigDecimal("100")) > 0) {
                throw new IllegalArgumentException("Cotação inválida");
            }
        }
    }

    public record RiskLimits(BigDecimal perOrder, BigDecimal dailyExposure) {
        public RiskLimits {
            Objects.requireNonNull(perOrder, "perOrder");
            Objects.requireNonNull(dailyExposure, "dailyExposure");
            if (perOrder.signum() <= 0 || dailyExposure.signum() <= 0) {
                throw new IllegalArgumentException("Os limites devem ser positivos");
            }
        }
    }

    public record PositionView(int quantity, BigDecimal averagePrice, BigDecimal currentPrice,
                               BigDecimal estimatedValue) {
    }

    public record WalletView(BigDecimal availableBalance, Map<String, PositionView> positions) {
        public WalletView {
            positions = Map.copyOf(positions);
        }
    }

    public record AuditEvent(Instant occurredAt, String userId, String action, String result, String orderId) {
    }

    public static final class Session {
        private final String username;
        private final UserRole role;
        private final String investorId;
        private final Instant authenticatedAt;

        Session(String username, UserRole role, String investorId, Instant authenticatedAt) {
            this.username = username;
            this.role = role;
            this.investorId = investorId;
            this.authenticatedAt = authenticatedAt;
        }

        public String username() {
            return username;
        }

        public UserRole role() {
            return role;
        }

        public String investorId() {
            return investorId;
        }

        public Instant authenticatedAt() {
            return authenticatedAt;
        }
    }

    public static final class Order {
        private final String id;
        private final String investorId;
        private final OrderSide side;
        private final OrderType type;
        private final String symbol;
        private final int quantity;
        private final BigDecimal unitPrice;
        private final String idempotencyKey;
        private final Instant createdAt;
        private OrderStatus status = OrderStatus.CREATED;
        private String reason;

        Order(String id, String investorId, OrderSide side, OrderType type, String symbol,
              int quantity, BigDecimal unitPrice, String idempotencyKey, Instant createdAt) {
            this.id = id;
            this.investorId = investorId;
            this.side = side;
            this.type = type;
            this.symbol = symbol;
            this.quantity = quantity;
            this.unitPrice = unitPrice;
            this.idempotencyKey = idempotencyKey;
            this.createdAt = createdAt;
        }

        void transitionTo(OrderStatus next) {
            boolean allowed = switch (status) {
                case CREATED -> next == OrderStatus.VALIDATED || next == OrderStatus.REJECTED;
                case VALIDATED -> next == OrderStatus.SENT || next == OrderStatus.CANCELLED;
                case SENT -> next == OrderStatus.EXECUTED || next == OrderStatus.REJECTED
                        || next == OrderStatus.CANCELLED || next == OrderStatus.FAILED;
                case EXECUTED, REJECTED, CANCELLED, FAILED -> false;
            };
            if (!allowed) {
                throw new IllegalStateException("Transição de status inválida: " + status + " -> " + next);
            }
            status = next;
        }

        void setReason(String reason) {
            this.reason = reason;
        }

        public String id() {
            return id;
        }

        public String investorId() {
            return investorId;
        }

        public OrderSide side() {
            return side;
        }

        public OrderType type() {
            return type;
        }

        public String symbol() {
            return symbol;
        }

        public int quantity() {
            return quantity;
        }

        public BigDecimal unitPrice() {
            return unitPrice;
        }

        public BigDecimal totalValue() {
            return unitPrice.multiply(BigDecimal.valueOf(quantity));
        }

        public String idempotencyKey() {
            return idempotencyKey;
        }

        public Instant createdAt() {
            return createdAt;
        }

        public OrderStatus status() {
            return status;
        }

        public String reason() {
            return reason;
        }
    }
}
