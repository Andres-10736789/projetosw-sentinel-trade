-- Esquema PostgreSQL de referência. A aplicação atual mantém os dados em memória.

CREATE TABLE investors (
    id VARCHAR(36) PRIMARY KEY,
    name VARCHAR(100) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE users (
    username VARCHAR(32) PRIMARY KEY,
    password_hash BYTEA NOT NULL,
    password_salt BYTEA NOT NULL,
    mfa_hash BYTEA NOT NULL,
    mfa_salt BYTEA NOT NULL,
    role VARCHAR(20) NOT NULL CHECK (
        role IN ('INVESTOR', 'ADMINISTRATOR', 'RISK_ANALYST', 'AUDITOR', 'SIMULATED_BROKER')
    ),
    investor_id VARCHAR(36) UNIQUE REFERENCES investors(id)
);

CREATE TABLE assets (
    symbol VARCHAR(10) PRIMARY KEY,
    asset_type VARCHAR(20) NOT NULL CHECK (asset_type IN ('STOCK', 'ETF', 'REAL_ESTATE_FUND')),
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE quotes (
    symbol VARCHAR(10) PRIMARY KEY REFERENCES assets(symbol),
    price DECIMAL(15, 2) NOT NULL CHECK (price > 0),
    variation_percent DECIMAL(7, 4) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE wallets (
    investor_id VARCHAR(36) PRIMARY KEY REFERENCES investors(id),
    available_balance DECIMAL(15, 2) NOT NULL CHECK (available_balance >= 0)
);

CREATE TABLE positions (
    investor_id VARCHAR(36) NOT NULL REFERENCES investors(id),
    symbol VARCHAR(10) NOT NULL REFERENCES assets(symbol),
    quantity INTEGER NOT NULL CHECK (quantity >= 0),
    average_price DECIMAL(15, 2) NOT NULL CHECK (average_price > 0),
    PRIMARY KEY (investor_id, symbol)
);

CREATE TABLE risk_limits (
    investor_id VARCHAR(36) PRIMARY KEY REFERENCES investors(id),
    per_order DECIMAL(15, 2) NOT NULL CHECK (per_order > 0),
    daily_exposure DECIMAL(15, 2) NOT NULL CHECK (daily_exposure > 0)
);

CREATE TABLE orders (
    id VARCHAR(36) PRIMARY KEY,
    investor_id VARCHAR(36) NOT NULL REFERENCES investors(id),
    side VARCHAR(4) NOT NULL CHECK (side IN ('BUY', 'SELL')),
    order_type VARCHAR(6) NOT NULL CHECK (order_type IN ('MARKET', 'LIMIT')),
    symbol VARCHAR(10) NOT NULL REFERENCES assets(symbol),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price DECIMAL(15, 2) NOT NULL CHECK (unit_price > 0),
    status VARCHAR(10) NOT NULL CHECK (
        status IN ('CREATED', 'VALIDATED', 'SENT', 'EXECUTED', 'REJECTED', 'CANCELLED', 'FAILED')
    ),
    reason VARCHAR(200),
    idempotency_key VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_orders_idempotency
    ON orders (investor_id, idempotency_key, created_at);

CREATE TABLE audit_events (
    id VARCHAR(36) PRIMARY KEY,
    occurred_at TIMESTAMPTZ NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    action VARCHAR(40) NOT NULL,
    result VARCHAR(200) NOT NULL,
    order_id VARCHAR(36) REFERENCES orders(id)
);
