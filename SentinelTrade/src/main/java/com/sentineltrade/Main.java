package com.sentineltrade;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;

import com.sentineltrade.Model.AssetType;
import com.sentineltrade.Model.BrokerResult;
import com.sentineltrade.Model.OrderSide;
import com.sentineltrade.Model.OrderType;
import com.sentineltrade.Model.Quote;
import com.sentineltrade.Model.UserRole;

public final class Main {
        private static final SecureRandom RANDOM = new SecureRandom();

        private Main() {
        }

        public static void main(String[] args) {
                TradingStore store = new TradingStore();
                Clock demoClock = Clock.fixed(Instant.parse("2026-11-24T15:00:00Z"),
                                ZoneId.of("America/Sao_Paulo"));
                Instant quoteTime = demoClock.instant();
                InMemoryMarketData marketData = new InMemoryMarketData();
                TradingService.ExchangeGateway exchange = new TradingService.ExchangeGateway() {
                        @Override
                        public boolean isAvailable() {
                                return true;
                        }

                        @Override
                        public boolean send(Model.Order order) {
                                return true;
                        }
                };
                TradingService service = new TradingService(store, marketData, exchange,
                                (investorId, message) -> System.out.println("Notificação: " + message),
                                demoClock);
                AuthService auth = new AuthService(demoClock);
                String adminPassword = UUID.randomUUID().toString();
                String adminMfa = randomMfaCode();
                auth.createAccount("admin", adminPassword, adminMfa, UserRole.ADMINISTRATOR, null);
                TradingApplication app = new TradingApplication(service, auth);
                var administrator = app.authenticate("admin", adminPassword, adminMfa);
                app.registerAsset(administrator, new Quote("ITUB4", AssetType.STOCK, new BigDecimal("35.20"), quoteTime,
                                new BigDecimal("1.25")));
                app.registerAsset(administrator, new Quote("BOVA11", AssetType.ETF, new BigDecimal("128.50"), quoteTime,
                                new BigDecimal("-0.40")));
                app.registerAsset(administrator, new Quote("HGLG11", AssetType.REAL_ESTATE_FUND,
                                new BigDecimal("160.00"), quoteTime, new BigDecimal("0.15")));
                String investorPassword = UUID.randomUUID().toString();
                String investorMfa = randomMfaCode();
                var investor = app.createInvestor(administrator, "Investidor de demonstração", "investidor",
                                "investidor@example.com", investorPassword, investorMfa,
                                new BigDecimal("10000.00"), new BigDecimal("5000.00"), new BigDecimal("10000.00"));
                store.addInitialPosition( investor.id(),
                                "ITUB4",
                                10,
                                new BigDecimal("35.20"));
                String brokerPassword = UUID.randomUUID().toString();
                String brokerMfa = randomMfaCode();
                app.createOperator(administrator, "bolsa", brokerPassword, brokerMfa, UserRole.SIMULATED_BROKER);
                var investorSession = app.authenticate("investidor", investorPassword, investorMfa);
                var brokerSession = app.authenticate("bolsa", brokerPassword, brokerMfa);

                System.out.println("Cotações simuladas:");
                app.quotes(investorSession)
                                .forEach(quote -> System.out.println("  " + quote.symbol() + ": R$ " + quote.price()
                                                + " (" + quote.variationPercent() + "%) em " + quote.receivedAt()));

                var order = app.submitOrder(investorSession, OrderSide.SELL, OrderType.MARKET,
                                "ITUB4", 10, null, "demo-order-1");
                System.out.println("Ordem " + order.id() + " está " + order.status());
                if (order.status() != com.sentineltrade.Model.OrderStatus.SENT) {
                        System.out.println("A ordem nao pode ser enviada.");
                        return;
                }
                app.reportBrokerResult(brokerSession, order.id(), BrokerResult.EXECUTED);
                System.out.println("Após execução simulada: " + order.status());
                var wallet = app.wallet(investorSession);
                System.out.println("Saldo disponível: R$ " + wallet.availableBalance());
                wallet.positions().forEach((symbol,
                                position) -> System.out.println("Posição " + symbol + ": " + position.quantity()
                                                + " cotas, preço médio R$ " + position.averagePrice()
                                                + ", valor estimado R$ " + position.estimatedValue()));
        }

        private static String randomMfaCode() {
                return String.format(java.util.Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
        }
}
