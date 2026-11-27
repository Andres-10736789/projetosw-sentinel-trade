# Requisitos mínimos do SentinelTrade

## Visão

O SentinelTrade é uma plataforma simulada de negociação. Investidores autenticados consultam carteira e cotações e enviam ordens de compra e venda, sujeitas a saldo, posição, limites e validações. Não conecta a uma bolsa real nem movimenta dinheiro real.

## Atores

| Ator | Responsabilidade |
|---|---|
| Investidor | Consultar carteira, cotações e histórico; enviar e cancelar ordens próprias. |
| Administrador | Cadastrar investidores, ativos e limites; criar perfis operacionais. |
| Analista de Risco | Consultar e alterar limites de risco. |
| Corretora/Bolsa simulada | Receber ordens e informar execução ou falha. |
| Provedor de cotações | Fornecer preços simulados. |
| Serviço de Notificação | Informar eventos relevantes ao investidor. |
| Serviço de Auditoria | Registrar ações e mudanças de estado. |

## Requisitos funcionais

| ID | Requisito | Critério de aceitação |
|---|---|---|
| RF01 | Autenticar usuários | Usuário válido com senha e MFA acessa; credenciais inválidas são negadas. |
| RF02 | Exigir segundo fator simulado | O acesso só ocorre após validar o código MFA. |
| RF03 | Consultar carteira | Exibe saldo, posições, quantidades, preço médio e valor estimado. |
| RF04 | Consultar cotações | Exibe preço, horário e variação simulada. |
| RF05 | Enviar ordem de compra | Aceita somente com saldo e limite disponíveis. |
| RF06 | Enviar ordem de venda | Aceita somente com posição disponível. |
| RF07 | Cancelar ordem | Permite cancelar ordem não executada; ordem executada não pode ser cancelada. |
| RF08 | Validar ordem antes do envio | Entradas inválidas, saldo/posição insuficiente, limite excedido ou mercado fechado impedem o envio. |
| RF09 | Registrar ciclo da ordem | O investidor consulta status e histórico das próprias ordens. |
| RF10 | Registrar auditoria | Criação, validação, rejeição, envio, cancelamento e execução geram evento. |
| RF11 | Notificar eventos críticos | Gera notificação para execução, rejeição, cancelamento ou falha. |
| RF12 | Gerenciar ativos e parâmetros | Administrador gerencia ativos; administrador e analista de risco ajustam limites. |

## Requisitos não funcionais

| ID | Requisito | Aplicação no protótipo |
|---|---|---|
| RNF01 | Segurança | Senha com hash e salt, MFA simulado, controle de perfil e validação de entrada. |
| RNF02 | Integridade | Ordem exige investidor, ativo, tipo, quantidade e preço válidos. |
| RNF03 | Auditabilidade | Eventos críticos são rastreáveis e não há API para editar/remover eventos. |
| RNF04 | Disponibilidade | Falha da corretora simulada não altera carteira; reserva é liberada e ordem marcada como falha. |
| RNF05 | Desempenho | Operações são locais e em memória, adequadas à demonstração acadêmica. |
| RNF06 | Confiabilidade | Chave de idempotência evita reprocessamento; falha não duplica execução. |
| RNF07 | Manutenibilidade | Código, documentação, scripts SQL e testes organizados no Git. |
| RNF08 | Privacidade | A fachada da aplicação limita dados de carteira/histórico ao investidor autenticado. |

