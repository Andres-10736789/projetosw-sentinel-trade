# Matriz de rastreabilidade dos requisitos mínimos

| Requisito | Caso de uso | Controle | Evidência |
|---|---|---|---|
| RF01, RF02 | Autenticar-se com MFA | Hash PBKDF2 com salt, comparação MFA, sessão com perfil | Testes de login válido e fatores incorretos |
| RF03 | Consultar carteira | Restringe por sessão; quantidade, preço médio e valor atual | Teste de preço médio e valor estimado |
| RF04 | Consultar cotação | Catálogo simulado com preço, horário e variação | Demonstração e teste de catálogo |
| RF05, RF06, RF08 | Enviar ordem de compra/venda | Validação de saldo/posição, limite, mercado e cotação | Testes de rejeição, reserva e liquidação |
| RF07 | Cancelar ordem | Transições permitidas e liberação de reserva | Teste de cancelamento e ordem executada |
| RF09 | Consultar status/histórico | Consulta de status e histórico restrita ao investidor | Testes de status e titularidade |
| RF10 | Registrar auditoria | Eventos imutáveis em memória em cada transição | Testes da trilha e da API somente leitura |
| RF11 | Enviar notificação | Interface simulada em execução, rejeição, cancelamento e falha | Teste de eventos críticos |
| RF12 | Gerenciar ativos/limites | Ativos pelo administrador; limites pelo administrador/analista, com consulta e auditoria | Testes de gestão de ativo e limite |
| RNF01, RNF08 | Autenticar e controlar acesso | Hash de senha, MFA e `TradingApplication` como fachada autorizada | Testes de autenticação/perfil |
| RNF02 | Validar ordem | Formato, quantidade, preço, saldo, posição e limites | Testes automatizados |
| RNF03 | Rastrear eventos | Eventos imutáveis via API pública; dados mantidos em memória | Testes da trilha e API somente leitura |
| RNF04 | Tratar indisponibilidade | Falha do adaptador termina a ordem em falha e libera reserva; corretora também pode rejeitar ordem enviada | Testes de falha e rejeição da corretora |
| RNF05 | Atender consultas no ambiente simulado | Consultas locais usam armazenamento em memória, sem chamadas externas | Testes de consulta; sem meta de latência de produção |
| RNF06 | Evitar duplicidade | Chave de idempotência de uma hora e execução só no estado enviado | Teste de chave repetida |
| RNF07 | Manter o projeto organizado | Maven, fontes, testes, documentos e SQL separados | Estrutura do repositório |


