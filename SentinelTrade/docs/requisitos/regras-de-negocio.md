# Regras de negócio

| ID | Descrição | Relacionado |
|---|---|---|
| RN-01 | Uma ordem de compra exige saldo disponível suficiente para quantidade vezes preço e limite de risco configurado. | RF-05, RF-08 |
| RN-02 | Uma ordem de venda exige posição disponível suficiente do ativo e limite de risco configurado. | RF-06, RF-08 |
| RN-03 | Uma chave de idempotência repetida pelo mesmo investidor dentro de uma hora retorna a mesma ordem, sem processá-la novamente. | RF-05, RF-06, RNF-06 |
| RN-04 | Ordens nos estados finais `EXECUTED`, `REJECTED`, `CANCELLED` ou `FAILED` não podem voltar a um estado anterior. | RF-07, RF-09 |
| RN-05 | Cada transição de estado da ordem gera um evento de auditoria. | RF-10, RNF-03 |
| RN-06 | Somente administradores criam investidores, ativos e perfis operacionais. Administradores e analistas de risco podem alterar limites. | RF-12, RNF-01 |
| RN-07 | O investidor só consulta sua própria carteira, histórico e status de ordens, e só pode cancelar suas próprias ordens. | RF-03, RF-07, RF-09, RNF-08 |
| RN-08 | Uma ordem só é enviada em dia útil, entre 10h e 17h, no horário de São Paulo. | RF-08 |
| RN-09 | Uma cotação com mais de cinco segundos não pode ser usada para validar uma ordem. | RF-04, RF-08 |
| RN-10 | Falha ou indisponibilidade da corretora não pode alterar indevidamente a carteira; após uma reserva, falha ou rejeição libera o saldo ou a posição reservada. | RF-08, RNF-04 |
| RN-11 | Execução, rejeição, cancelamento e falha da ordem geram uma notificação simulada ao investidor. | RF-11 |
| RN-12 | Em uma venda, saldo e posição só são atualizados quando a corretora simulada confirma a execução. | RF-06, RNF-02, RNF-04 |

