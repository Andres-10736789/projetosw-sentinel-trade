# SentinelTrade

## Aluno

- Andrés dos Santos Boada — RA 10736789

## Objetivo

Protótipo acadêmico de uma plataforma simulada para investidores consultarem carteira e cotações e enviarem ordens de compra e venda. As operações, cotações, corretora e notificações são simuladas: não há bolsa real nem dinheiro real.

## Tecnologias

- Java 21.
- Maven para compilação.
- PostgreSQL
- Drawio

## Execução

Requer Java 21 e Maven:

```bash
mvn compile
java -cp target/classes com.sentineltrade.Main
```

A demonstração cria contas, ativos e cotações fictícios, autentica com senha e segundo fator simulado, envia uma ordem e recebe o resultado de execução da corretora simulada. A interface da corretora também aceita os resultados de rejeição e falha, liberando a reserva e notificando o investidor. As credenciais descartáveis são geradas aleatoriamente e usadas internamente, sem serem exibidas ou armazenadas.

Executar os testes manuais automatizados:

```bash
mvn test-compile
java -cp target/test-classes:target/classes com.sentineltrade.TradingServiceSelfTest
```

O MFA desta versão compara um código de seis dígitos cadastrado para a conta; não é TOTP e não deve ser usado em produção.
Os testes cobrem autenticação e autorização, carteira, cotações, ordens, ciclo de status, idempotência, auditoria, notificações e falhas/rejeições da corretora simulada.

## Organização

```text
database/                        esquema e dados iniciais PostgreSQL
docs/uml/casos-de-uso/           descrições e diagrama editável Draw.io
docs/requisitos/                 requisitos mínimos e rastreabilidade
src/main/java/com/sentineltrade/ código Java
src/test/java/com/sentineltrade/ testes executáveis
```

## Requisitos e UML

- [Requisitos mínimos](docs/requisitos/requisitos.md)
- [Regras de negócio](docs/requisitos/regras-de-negocio.md)
- [Matriz de rastreabilidade](docs/requisitos/matriz-rastreabilidade.md)
- [Casos de uso críticos](docs/uml/casos-de-uso/casos-de-uso.md)
- [Codigo do Diagrama Draw.io](docs/uml/casos-de-uso/sentineltrade-casos-de-uso.drawio)
- [Diagrama dos Casos de uso](docs/uml/casos-de-uso/CasosdeUsoDiagrama.png)

## ATENÇÃO

Este programa é apenas um prototipo e portanto opera com dados e operações simuladas, nada aqui está conectado a um mercado real ou contas reais
