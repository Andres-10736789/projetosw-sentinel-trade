package com.sentineltrade;

import com.sentineltrade.Model.AuditEvent;
import com.sentineltrade.Model.BrokerResult;
import com.sentineltrade.Model.Investor;
import com.sentineltrade.Model.Order;
import com.sentineltrade.Model.OrderSide;
import com.sentineltrade.Model.OrderType;
import com.sentineltrade.Model.Quote;
import com.sentineltrade.Model.Session;
import com.sentineltrade.Model.UserRole;
import com.sentineltrade.Model.WalletView;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

public final class TradingApplication {
    private final TradingService tradingService;
    private final AuthService authService;

    public TradingApplication(TradingService tradingService, AuthService authService) {
        this.tradingService = Objects.requireNonNull(tradingService);
        this.authService = Objects.requireNonNull(authService);
    }

    public Session authenticate(String username, String password, String mfaCode) {
        return authService.authenticate(username, password, mfaCode);
    }

    public synchronized Investor createInvestor(Session session, String name, String username, String email,
                                   String password,
                                   String mfaCode, BigDecimal initialBalance, BigDecimal perOrderLimit,
                                   BigDecimal dailyExposureLimit) {
        requireRole(session, UserRole.ADMINISTRATOR);
        authService.validateNewAccount(username, password, mfaCode, UserRole.INVESTOR, "pending");
        new Model.RiskLimits(perOrderLimit, dailyExposureLimit);
        if (initialBalance == null || initialBalance.signum() < 0) {
            throw new IllegalArgumentException("Saldo inicial inválido");
        }
        Investor investor = tradingService.registerInvestor(name, email, initialBalance);
        authService.createAccount(username, password, mfaCode, UserRole.INVESTOR, investor.id());
        tradingService.setLimits(investor.id(), perOrderLimit, dailyExposureLimit);
        return investor;
    }

    public synchronized void createOperator(Session session, String username, String password, String mfaCode,
                                            UserRole role) {
        requireRole(session, UserRole.ADMINISTRATOR);
        if (role != UserRole.RISK_ANALYST && role != UserRole.AUDITOR
                && role != UserRole.SIMULATED_BROKER) {
            throw new IllegalArgumentException("Perfil de operador inválido");
        }
        authService.validateNewAccount(username, password, mfaCode, role, null);
        authService.createAccount(username, password, mfaCode, role, null);
        tradingService.recordAudit(session.username(), "OPERATOR_CREATED", role.name());
    }

    public void registerAsset(Session session, Quote quote) {
        requireRole(session, UserRole.ADMINISTRATOR);
        tradingService.registerAsset(Objects.requireNonNull(quote));
        tradingService.recordAudit(session.username(), "ASSET_REGISTERED", quote.symbol());
    }

    public void setRiskLimits(Session session, String investorId, BigDecimal perOrderLimit,
                              BigDecimal dailyExposureLimit) {
        requireAnyRole(session, UserRole.ADMINISTRATOR, UserRole.RISK_ANALYST);
        tradingService.setLimits(investorId, perOrderLimit, dailyExposureLimit);
        tradingService.recordAudit(session.username(), "LIMITS_CHANGED", investorId);
    }

    public Model.RiskLimits riskLimits(Session session, String investorId) {
        requireAnyRole(session, UserRole.ADMINISTRATOR, UserRole.RISK_ANALYST);
        return tradingService.limits(investorId);
    }

    public WalletView wallet(Session session) {
        requireRole(session, UserRole.INVESTOR);
        return tradingService.wallet(session.investorId());
    }

    public List<Quote> quotes(Session session) {
        requireAuthenticated(session);
        return tradingService.quotes();
    }

    public Order submitOrder(Session session, OrderSide side, OrderType type, String symbol, int quantity,
                             BigDecimal limitPrice, String idempotencyKey) {
        requireRole(session, UserRole.INVESTOR);
        return tradingService.submitOrder(session.investorId(), side, type, symbol, quantity,
                limitPrice, idempotencyKey);
    }

    public Order cancelOrder(Session session, String orderId) {
        requireRole(session, UserRole.INVESTOR);
        return tradingService.cancelOrder(session.investorId(), orderId);
    }

    public Order executeSimulatedOrder(Session session, String orderId) {
        return reportBrokerResult(session, orderId, BrokerResult.EXECUTED);
    }

    public Order reportBrokerResult(Session session, String orderId, BrokerResult result) {
        requireRole(session, UserRole.SIMULATED_BROKER);
        return tradingService.completeOrderFromBroker(orderId, result);
    }

    public List<Order> history(Session session) {
        requireRole(session, UserRole.INVESTOR);
        return tradingService.history(session.investorId());
    }

    public Order orderStatus(Session session, String orderId) {
        requireRole(session, UserRole.INVESTOR);
        return tradingService.orderStatus(session.investorId(), orderId);
    }

    public List<Order> ordersForRiskReview(Session session) {
        requireRole(session, UserRole.RISK_ANALYST);
        return tradingService.ordersForRiskReview();
    }

    public List<AuditEvent> auditEvents(Session session) {
        requireRole(session, UserRole.AUDITOR);
        return tradingService.auditEvents();
    }

    private static void requireAuthenticated(Session session) {
        if (session == null) {
            throw new SecurityException("Autenticação necessária");
        }
    }

    private static void requireRole(Session session, UserRole role) {
        requireAuthenticated(session);
        if (session.role() != role) {
            throw new SecurityException("Acesso não autorizado");
        }
    }

    private static void requireAnyRole(Session session, UserRole first, UserRole second) {
        requireAuthenticated(session);
        if (session.role() != first && session.role() != second) {
            throw new SecurityException("Acesso não autorizado");
        }
    }
}
