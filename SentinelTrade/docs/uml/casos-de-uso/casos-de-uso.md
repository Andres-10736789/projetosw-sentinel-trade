# Casos de uso críticos

## UC-01 — Enviar ordem de compra

- **Ator principal:** Investidor.
- **Objetivo:** comprar um ativo simulado.
- **Pré-condições:** sessão de investidor autenticada com MFA; ativo, cotação recente e limites cadastrados.
- **Fluxo principal:** investidor informa ativo, quantidade, tipo e chave idempotente; sistema valida formato, mercado, cotação, limite e saldo; reserva saldo; cria e transmite a ordem; registra auditoria; corretora simulada confirma; sistema liquida a ordem e notifica.
- **Fluxos alternativos:** formato inválido gera erro de validação; mercado fechado, cotação antiga, limite ou saldo insuficiente rejeitam a ordem com motivo; a corretora simulada pode rejeitar ou falhar após o envio, e a reserva é liberada; chave repetida retorna a ordem existente.
- **Pós-condições:** ordem fica rastreável; após execução, saldo e posição são atualizados uma única vez.
- **Regras:** RN 1, 3, 4, 5, 8, 9 e 10.
- **Requisitos:** RF01, RF02, RF05, RF08, RF09, RF10, RF11; RNF01, RNF02, RNF03, RNF04, RNF06 e RNF08.

## UC-02 — Enviar ordem de venda

- **Ator principal:** Investidor.
- **Objetivo:** vender um ativo que possui.
- **Pré-condições:** sessão autenticada; posição disponível, cotação recente e limite configurado.
- **Fluxo principal:** investidor informa ativo, quantidade e chave; sistema valida entrada, posição, limite e horário; bloqueia a quantidade; transmite a ordem; registra os eventos; corretora simulada confirma; sistema reduz posição, credita o saldo e notifica.
- **Fluxos alternativos:** ativo/quantidade inválidos, posição insuficiente, limite excedido, mercado fechado ou cotação antiga impedem o envio; rejeição ou falha da corretora libera a posição bloqueada.
- **Pós-condições:** ordem aparece no histórico próprio; posição e saldo só mudam com execução confirmada.
- **Regras:** RN 2, 3, 4, 5, 7, 8 e 10.
- **Requisitos:** RF01, RF02, RF06, RF08, RF09, RF10 e RF11; RNF01, RNF02, RNF03, RNF04, RNF06 e RNF08.

## UC-03 — Cancelar ordem

- **Ator principal:** Investidor.
- **Objetivo:** cancelar uma ordem própria ainda não executada.
- **Pré-condições:** investidor autenticado; ordem existente e pertencente ao investidor.
- **Fluxo principal:** investidor solicita cancelamento; sistema verifica titularidade e estado; muda o estado para cancelada; libera reserva; registra auditoria e notifica.
- **Fluxos alternativos:** ordem de outro investidor não é encontrada; ordem executada ou em estado final não pode ser cancelada.
- **Pós-condições:** ordem fica `CANCELLED`, reserva é liberada e o evento permanece rastreável.
- **Regras:** RN 3, 4, 5, 6 e 7.
- **Requisitos:** RF01, RF02, RF07, RF09, RF10 e RF11; RNF01, RNF03 e RNF08.
