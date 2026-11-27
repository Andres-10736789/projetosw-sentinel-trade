-- Dados fictícios para popular o catálogo e as cotações em um banco local.
INSERT INTO assets (symbol, asset_type) VALUES
    ('ITUB4', 'STOCK'),
    ('BOVA11', 'ETF'),
    ('HGLG11', 'REAL_ESTATE_FUND');

INSERT INTO quotes (symbol, price, variation_percent, received_at) VALUES
    ('ITUB4', 35.20, 1.2500, CURRENT_TIMESTAMP),
    ('BOVA11', 128.50, -0.4000, CURRENT_TIMESTAMP),
    ('HGLG11', 160.00, 0.1500, CURRENT_TIMESTAMP);
