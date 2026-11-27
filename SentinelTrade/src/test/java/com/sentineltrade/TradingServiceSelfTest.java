package com.sentineltrade;

import com.sentineltrade.Model.AssetType;
import com.sentineltrade.Model.BrokerResult;
import com.sentineltrade.Model.Order;
import com.sentineltrade.Model.OrderSide;
import com.sentineltrade.Model.OrderStatus;
import com.sentineltrade.Model.OrderType;
import com.sentineltrade.Model.Quote;
import com.sentineltrade.Model.Session;
import com.sentineltrade.Model.UserRole;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

public final class TradingServiceSelfTest {
    private static final Instant MARKET_TIME = Instant.parse("2026-11-24T15:00:00Z");

    private TradingServiceSelfTest() {
    }

    private static void expectIllegalArgument(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("era esperada uma IllegalArgumentException");
    }

    public static void main(String[] args) {
        buyReservesCashAndCancelReleasesIt();
        insufficientBalanceIsRejected();
        dailyExposureIncludesEachOrderOnlyOnce();
        duplicateIdempotencyKeyReturnsSameOrder();
        closedMarketRejectsOrder();
        saleReservesPositionAndAddsCashWhenExecuted();
        staleQuoteIsRejected();
        roundedPriceMustRemainPositive();
        unavailableExchangeDoesNotAcceptOrder();
        completedOrderCannotBeCancelled();
        authenticationRequiresPasswordAndMfa();
        investorsCannotReadOtherRolesData();
        investorsCanOnlyAccessTheirOwnOrders();
        investorCanQueryOrderStatus();
        portfolioShowsAverageAndEstimatedValue();
        brokerFailureReleasesReservationAndAuditsFailure();
        brokerRejectionReleasesReservationAndNotifiesInvestor();
        criticalOrderEventsNotifyInvestor();
        auditTrailIsCompleteAndReadOnly();
        administratorCanManageAssets();
        riskAnalystCanUpdateAndReviewLimits();
        System.out.println("Todos os testes passaram.");
    }

    private static void buyReservesCashAndCancelReleasesIt() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        Order order = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 2, null, "buy-1");

        check(order.status() == OrderStatus.SENT, "ordem válida deve ser enviada");
        check(fixture.service.wallet(fixture.investorId).availableBalance()
                .compareTo(new BigDecimal("9930.00")) == 0, "valor da compra deve ficar reservado");

        fixture.service.cancelOrder(fixture.investorId, order.id());
        check(order.status() == OrderStatus.CANCELLED, "ordem enviada deve poder ser cancelada");
        check(fixture.service.wallet(fixture.investorId).availableBalance()
                .compareTo(new BigDecimal("10000.00")) == 0, "cancelamento deve liberar o saldo");
    }

    private static void insufficientBalanceIsRejected() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        Order order = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 400, null, "buy-too-much");
        check(order.status() == OrderStatus.REJECTED, "saldo insuficiente deve rejeitar a ordem");
        check("saldo insuficiente".equals(order.reason()), "rejeição deve informar o motivo");
    }

    private static void dailyExposureIncludesEachOrderOnlyOnce() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        fixture.service.setLimits(fixture.investorId, new BigDecimal("20000.00"),
                new BigDecimal("10000.00"));
        Order first = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 200, null, "daily-1");
        Order second = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 100, null, "daily-2");
        check(first.status() == OrderStatus.SENT, "ordem dentro do limite diário deve ser enviada");
        check(second.status() == OrderStatus.REJECTED && "limite excedido".equals(second.reason()),
                "ordens do dia devem respeitar a exposição acumulada");
    }

    private static void duplicateIdempotencyKeyReturnsSameOrder() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        Order first = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "same-key");
        Order second = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "same-key");
        check(first == second, "chave repetida deve devolver a mesma ordem");
        check(fixture.service.history(fixture.investorId).size() == 1, "deve existir somente uma ordem");
    }

    private static void closedMarketRejectsOrder() {
        Fixture fixture = new Fixture(Instant.parse("2026-11-29T15:00:00Z"), true);
        Order order = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "closed-market");
        check(order.status() == OrderStatus.REJECTED, "mercado fechado deve rejeitar a ordem");
        check("mercado fechado".equals(order.reason()), "rejeição deve explicar que o mercado está fechado");
    }

    private static void completedOrderCannotBeCancelled() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        Order order = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "execute-1");
        fixture.service.completeOrder(fixture.investorId, order.id());
        check(order.status() == OrderStatus.EXECUTED, "ordem deve passar para executada");
        expectIllegalState(() -> fixture.service.cancelOrder(fixture.investorId, order.id()));
        expectIllegalState(() -> fixture.service.completeOrder(fixture.investorId, order.id()));
    }

    private static void authenticationRequiresPasswordAndMfa() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        AuthService auth = new AuthService(Clock.fixed(MARKET_TIME, ZoneOffset.UTC));
        auth.createAccount("investidor1", "senha-segura", "123456", UserRole.INVESTOR, fixture.investorId);
        Session session = auth.authenticate("investidor1", "senha-segura", "123456");
        check(session.role() == UserRole.INVESTOR, "login deve retornar o perfil autenticado");
        expectSecurity(() -> auth.authenticate("investidor1", "senha-segura", "000000"));
        expectSecurity(() -> auth.authenticate("investidor1", "senha-incorreta", "123456"));
    }

    private static void investorsCannotReadOtherRolesData() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        AuthService auth = new AuthService(Clock.fixed(MARKET_TIME, ZoneOffset.UTC));
        auth.createAccount("investidor1", "senha-segura", "123456", UserRole.INVESTOR, fixture.investorId);
        TradingApplication app = new TradingApplication(fixture.service, auth);
        Session investor = app.authenticate("investidor1", "senha-segura", "123456");
        expectSecurity(() -> app.auditEvents(investor));
    }

    private static void investorsCanOnlyAccessTheirOwnOrders() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        var otherInvestor = fixture.service.registerInvestor("Outro Investidor", "outro@example.com",
                new BigDecimal("10000.00"));
        fixture.service.setLimits(otherInvestor.id(), new BigDecimal("5000.00"),
                new BigDecimal("10000.00"));
        AuthService auth = new AuthService(Clock.fixed(MARKET_TIME, ZoneOffset.UTC));
        auth.createAccount("investidor1", "senha-segura", "123456", UserRole.INVESTOR, fixture.investorId);
        auth.createAccount("investidor2", "senha-segura", "654321", UserRole.INVESTOR, otherInvestor.id());
        TradingApplication app = new TradingApplication(fixture.service, auth);
        Session first = app.authenticate("investidor1", "senha-segura", "123456");
        Session second = app.authenticate("investidor2", "senha-segura", "654321");
        Order ownOrder = app.submitOrder(first, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "owned-order");
        check(app.history(second).isEmpty(), "histórico deve ser filtrado para o investidor autenticado");
        expectIllegalArgument(() -> app.cancelOrder(second, ownOrder.id()));
    }

    private static void investorCanQueryOrderStatus() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        AuthService auth = new AuthService(Clock.fixed(MARKET_TIME, ZoneOffset.UTC));
        auth.createAccount("investidor1", "senha-segura", "123456", UserRole.INVESTOR,
                fixture.investorId);
        TradingApplication app = new TradingApplication(fixture.service, auth);
        Session session = app.authenticate("investidor1", "senha-segura", "123456");
        Order order = app.submitOrder(session, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "status-1");
        check(app.orderStatus(session, order.id()).status() == OrderStatus.SENT,
                "investidor deve poder consultar o status atual da própria ordem");
    }

    private static void portfolioShowsAverageAndEstimatedValue() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        fixture.store.addInitialPosition(fixture.investorId, "ITUB4", 2, new BigDecimal("20.00"));
        Order order = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 2, null, "weighted-average");
        fixture.service.completeOrder(fixture.investorId, order.id());
        var position = fixture.service.wallet(fixture.investorId).positions().get("ITUB4");
        check(position.quantity() == 4, "carteira deve mostrar a quantidade após execução");
        check(position.averagePrice().compareTo(new BigDecimal("27.50")) == 0,
                "preço médio deve considerar compras anteriores");
        check(position.estimatedValue().compareTo(new BigDecimal("140.00")) == 0,
                "valor estimado deve usar a cotação atual");
    }

    private static void brokerFailureReleasesReservationAndAuditsFailure() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        fixture.service = fixture.serviceWithFailingExchange();
        Order order = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 2, null, "broker-failure");
        check(order.status() == OrderStatus.FAILED, "falha da corretora deve finalizar a ordem como falha");
        check(fixture.service.wallet(fixture.investorId).availableBalance()
                .compareTo(new BigDecimal("10000.00")) == 0, "falha deve liberar a reserva de saldo");
        check(fixture.service.auditEvents().stream().anyMatch(event ->
                        event.action().equals("ORDER_FAILED") && order.id().equals(event.orderId())),
                "falha deve gerar evento de auditoria");
    }

    private static void brokerRejectionReleasesReservationAndNotifiesInvestor() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        Order order = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 2, null, "broker-rejection");
        fixture.service.completeOrderFromBroker(order.id(), BrokerResult.REJECTED);
        check(order.status() == OrderStatus.REJECTED, "a corretora pode rejeitar uma ordem enviada");
        check(fixture.service.wallet(fixture.investorId).availableBalance()
                .compareTo(new BigDecimal("10000.00")) == 0, "rejeição deve liberar o saldo reservado");
        check(fixture.notifications.stream().anyMatch(message -> message.contains("rejeitada")),
                "rejeição da corretora deve notificar o investidor");
        expectIllegalState(() -> fixture.service.completeOrderFromBroker(order.id(), BrokerResult.EXECUTED));
    }

    private static void criticalOrderEventsNotifyInvestor() {
        Fixture cancelledFixture = new Fixture(MARKET_TIME, true);
        Order cancelled = cancelledFixture.service.submitOrder(cancelledFixture.investorId,
                OrderSide.BUY, OrderType.MARKET, "ITUB4", 1, null, "notify-cancel");
        cancelledFixture.service.cancelOrder(cancelledFixture.investorId, cancelled.id());
        check(cancelledFixture.notifications.stream().anyMatch(message -> message.contains("cancelada")),
                "cancelamento deve notificar o investidor");

        Fixture executedFixture = new Fixture(MARKET_TIME, true);
        Order executed = executedFixture.service.submitOrder(executedFixture.investorId,
                OrderSide.BUY, OrderType.MARKET, "ITUB4", 1, null, "notify-execute");
        executedFixture.service.completeOrder(executedFixture.investorId, executed.id());
        check(executedFixture.notifications.stream().anyMatch(message -> message.contains("executada")),
                "execução deve notificar o investidor");

        Fixture rejectedFixture = new Fixture(MARKET_TIME, true);
        rejectedFixture.service.submitOrder(rejectedFixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 400, null, "notify-reject");
        check(rejectedFixture.notifications.stream().anyMatch(message -> message.contains("rejeitada")),
                "rejeição de validação deve notificar o investidor");

        Fixture failedFixture = new Fixture(MARKET_TIME, true);
        failedFixture.service = failedFixture.serviceWithFailingExchange();
        failedFixture.service.submitOrder(failedFixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "notify-failure");
        check(failedFixture.notifications.stream().anyMatch(message -> message.contains("falhou")),
                "falha da corretora deve notificar o investidor");
    }

    private static void auditTrailIsCompleteAndReadOnly() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        Order order = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "audit-1");
        fixture.service.completeOrder(fixture.investorId, order.id());
        List<String> actions = fixture.service.auditEvents().stream()
                .filter(event -> order.id().equals(event.orderId()))
                .map(Model.AuditEvent::action)
                .toList();
        check(actions.containsAll(List.of("ORDER_CREATED", "ORDER_VALIDATED", "ORDER_SENT", "ORDER_EXECUTED")),
                "cada etapa relevante da ordem deve gerar auditoria");
        try {
            fixture.service.auditEvents().clear();
            throw new AssertionError("a lista de auditoria deve ser somente leitura");
        } catch (UnsupportedOperationException expected) {
            // A API pública não permite apagar eventos de auditoria.
        }
    }

    private static void administratorCanManageAssets() {
        TradingStore store = new TradingStore();
        InMemoryMarketData marketData = new InMemoryMarketData();
        TradingService.ExchangeGateway exchange = new TradingService.ExchangeGateway() {
            @Override
            public boolean isAvailable() {
                return true;
            }

            @Override
            public boolean send(Order order) {
                return true;
            }
        };
        TradingService service = new TradingService(store, marketData, exchange, (id, message) -> {
        }, Clock.fixed(MARKET_TIME, ZoneOffset.UTC));
        AuthService auth = new AuthService(Clock.fixed(MARKET_TIME, ZoneOffset.UTC));
        auth.createAccount("admin1", "senha-segura", "123456", UserRole.ADMINISTRATOR, null);
        TradingApplication app = new TradingApplication(service, auth);
        Session admin = app.authenticate("admin1", "senha-segura", "123456");
        app.registerAsset(admin, new Quote("BOVA11", AssetType.ETF, new BigDecimal("128.50"), MARKET_TIME,
                new BigDecimal("0.75")));
        check(app.quotes(admin).stream().anyMatch(quote -> quote.symbol().equals("BOVA11")
                        && quote.variationPercent().compareTo(new BigDecimal("0.75")) == 0),
                "administrador deve cadastrar cotação e variação simulada");
    }

    private static void riskAnalystCanUpdateAndReviewLimits() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        AuthService auth = new AuthService(Clock.fixed(MARKET_TIME, ZoneOffset.UTC));
        auth.createAccount("admin1", "senha-segura", "123456", UserRole.ADMINISTRATOR, null);
        TradingApplication app = new TradingApplication(fixture.service, auth);
        Session admin = app.authenticate("admin1", "senha-segura", "123456");
        app.createOperator(admin, "analista", "senha-segura", "234567", UserRole.RISK_ANALYST);
        app.createOperator(admin, "auditor", "senha-segura", "345678", UserRole.AUDITOR);
        Session analyst = app.authenticate("analista", "senha-segura", "234567");
        Session auditor = app.authenticate("auditor", "senha-segura", "345678");
        app.setRiskLimits(analyst, fixture.investorId, new BigDecimal("10.00"),
                new BigDecimal("100.00"));
        check(app.riskLimits(analyst, fixture.investorId).perOrder()
                        .compareTo(new BigDecimal("10.00")) == 0,
                "analista deve poder consultar os limites alterados");
        Order rejected = app.submitOrder(
                authenticateInvestor(fixture, auth, app), OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "risk-review");
        check(app.ordersForRiskReview(analyst).contains(rejected),
                "analista deve poder consultar ordens rejeitadas");
        check(app.auditEvents(auditor).stream().anyMatch(event ->
                        event.action().equals("LIMITS_CHANGED") && event.userId().equals("analista")),
                "auditor deve consultar quem alterou os limites");
        expectSecurity(() -> app.ordersForRiskReview(admin));
        expectSecurity(() -> app.setRiskLimits(auditor, fixture.investorId,
                new BigDecimal("20.00"), new BigDecimal("200.00")));
    }

    private static Session authenticateInvestor(Fixture fixture, AuthService auth, TradingApplication app) {
        auth.createAccount("investidor1", "senha-segura", "123456", UserRole.INVESTOR,
                fixture.investorId);
        return app.authenticate("investidor1", "senha-segura", "123456");
    }

    private static void saleReservesPositionAndAddsCashWhenExecuted() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        fixture.store.addInitialPosition(fixture.investorId, "ITUB4", 3, new BigDecimal("35.00"));
        Order order = fixture.service.submitOrder(fixture.investorId, OrderSide.SELL, OrderType.MARKET,
                "ITUB4", 2, null, "sell-1");
        check(fixture.service.wallet(fixture.investorId).positions().get("ITUB4").quantity() == 3,
                "ordem enviada mantém a posição até a execução");
        fixture.service.completeOrder(fixture.investorId, order.id());
        check(fixture.service.wallet(fixture.investorId).positions().get("ITUB4").quantity() == 1,
                "execução deve atualizar a posição");
        check(fixture.service.wallet(fixture.investorId).availableBalance()
                .compareTo(new BigDecimal("10070.00")) == 0, "execução deve creditar o valor da venda");
    }

    private static void staleQuoteIsRejected() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        fixture.service = fixture.serviceWithQuote(MARKET_TIME.minusSeconds(6));
        Order order = fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "stale-quote");
        check(order.status() == OrderStatus.REJECTED, "cotação antiga deve rejeitar a ordem");
        check("cotação desatualizada".equals(order.reason()), "rejeição deve explicar a cotação antiga");
    }

    private static void roundedPriceMustRemainPositive() {
        Fixture fixture = new Fixture(MARKET_TIME, true);
        fixture.service = fixture.serviceWithPrice(new BigDecimal("0.004"));
        expectIllegalArgument(() -> fixture.service.submitOrder(fixture.investorId, OrderSide.BUY,
                OrderType.MARKET, "ITUB4", 1, null, "rounds-to-zero"));
        check(fixture.service.history(fixture.investorId).isEmpty(),
                "preço inválido não deve criar ordem");
    }

    private static void unavailableExchangeDoesNotAcceptOrder() {
        Fixture fixture = new Fixture(MARKET_TIME, false);
        expectIllegalState(() -> fixture.service.submitOrder(fixture.investorId, OrderSide.BUY, OrderType.MARKET,
                "ITUB4", 1, null, "exchange-down"));
        check(fixture.service.history(fixture.investorId).isEmpty(),
                "bolsa indisponível não deve criar uma ordem");
    }

    private static void expectIllegalState(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException expected) {
            return;
        }
        throw new AssertionError("era esperada uma IllegalStateException");
    }

    private static void expectSecurity(Runnable action) {
        try {
            action.run();
        } catch (SecurityException expected) {
            return;
        }
        throw new AssertionError("era esperada uma SecurityException");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static final class Fixture {
        private final TradingStore store = new TradingStore();
        private final Instant now;
        private final boolean exchangeAvailable;
        private final List<String> notifications = new ArrayList<>();
        private TradingService service;
        private final String investorId;

        private Fixture(Instant now, boolean exchangeAvailable) {
            this.now = now;
            this.exchangeAvailable = exchangeAvailable;
            service = serviceWithQuote(now);
            var investor = service.registerInvestor("Investidor", "investidor@example.com",
                    new BigDecimal("10000.00"));
            investorId = investor.id();
            service.setLimits(investorId, new BigDecimal("20000.00"), new BigDecimal("30000.00"));
        }

        private TradingService serviceWithQuote(Instant receivedAt) {
            Quote quote = new Quote("ITUB4", AssetType.STOCK, new BigDecimal("35.00"), receivedAt);
            TradingService.QuoteProvider provider = new TradingService.QuoteProvider() {
                @Override
                public Quote findQuote(String symbol) {
                    return "ITUB4".equals(symbol) ? quote : null;
                }

                @Override
                public List<Quote> allQuotes() {
                    return List.of(quote);
                }
            };
            TradingService.ExchangeGateway exchange = new TradingService.ExchangeGateway() {
                @Override
                public boolean isAvailable() {
                    return exchangeAvailable;
                }

                @Override
                public boolean send(Order order) {
                    return true;
                }
            };
            return new TradingService(store, provider, exchange,
                    (id, message) -> notifications.add(message), Clock.fixed(now, ZoneOffset.UTC));
        }

        private TradingService serviceWithFailingExchange() {
            Quote quote = new Quote("ITUB4", AssetType.STOCK, new BigDecimal("35.00"), now);
            TradingService.QuoteProvider provider = new TradingService.QuoteProvider() {
                @Override
                public Quote findQuote(String symbol) {
                    return "ITUB4".equals(symbol) ? quote : null;
                }

                @Override
                public List<Quote> allQuotes() {
                    return List.of(quote);
                }
            };
            TradingService.ExchangeGateway exchange = new TradingService.ExchangeGateway() {
                @Override
                public boolean isAvailable() {
                    return true;
                }

                @Override
                public boolean send(Order order) {
                    throw new IllegalStateException("simulated failure");
                }
            };
            return new TradingService(store, provider, exchange,
                    (id, message) -> notifications.add(message), Clock.fixed(now, ZoneOffset.UTC));
        }

        private TradingService serviceWithPrice(BigDecimal price) {
            Quote quote = new Quote("ITUB4", AssetType.STOCK, price, now);
            TradingService.QuoteProvider provider = new TradingService.QuoteProvider() {
                @Override
                public Quote findQuote(String symbol) {
                    return "ITUB4".equals(symbol) ? quote : null;
                }

                @Override
                public List<Quote> allQuotes() {
                    return List.of(quote);
                }
            };
            TradingService.ExchangeGateway exchange = new TradingService.ExchangeGateway() {
                @Override
                public boolean isAvailable() {
                    return exchangeAvailable;
                }

                @Override
                public boolean send(Order order) {
                    return true;
                }
            };
            return new TradingService(store, provider, exchange,
                    (id, message) -> notifications.add(message), Clock.fixed(now, ZoneOffset.UTC));
        }
    }
}
