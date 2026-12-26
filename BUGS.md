# Bugs

Todo bug encontrado entra aqui com o resultado errado, o certo e o teste que impede a volta. Os testes rodam antes de cada commit. O número é o mesmo da [issue](https://github.com/gabriel-neto7/cadence/issues?q=is%3Aissue).

## Regras
1. Escreva o teste e **veja reprovar** antes de corrigir.
2. **Falha de segurança só entra aqui, e na issue, depois de corrigida.** Antes disso, só o Gabriel sabe.
3. Nada de dado pessoal: exemplo, print e arquivo são sempre inventados.

O teste `todo bug registrado tem um teste` confere a tabela e barra o commit se uma regra que dá para conferir for quebrada.

## Corrigidos
| Nº | Data | Tipo | Resultado errado | Resultado certo | Versão | Teste |
|---|---|---|---|---|---|---|
| 1 | 2026-12-24 | visual | Letra fina demais no celular da Xiaomi, que ignora o peso de fonte variável | Um arquivo de fonte por peso, igual em todo celular | 2.0.1 | `nenhuma fonte e variavel` |
| 2 | 2026-12-24 | visual | Letra difícil de ler nas caixas amarelas | Contraste mínimo conferido nos temas | 2.0.1 | `texto sobre caixa preenchida tem contraste` |
| 3 | 2026-12-25 | dados | Duas cópias do mesmo dia no Google Drive | Uma cópia por dia | 2.0.4 | `copias no drive uma por dia as antigas saem e vazio nunca sobe` |
| 4 | 2026-12-26 | segurança | Arquivo com milhares de colchetes fechava o app | Arquivo recusado, e o app segue aberto | 2.0.7 | `colchetes sem fim sao recusados antes de ler` |
| 5 | 2026-12-26 | segurança | Data no ano 1 era aceita, e abrir as estatísticas fechava o app | Só datas de 2000 a 2199 | 2.0.7 | `data absurda nao trava as contas` |
| 6 | 2026-12-26 | segurança | Arquivo gigante era lido inteiro para a memória | A leitura para em 8 MB | 2.0.7 | `leitura para no limite de tamanho` |
| 7 | 2026-12-26 | segurança | Número, texto e quantidade sem teto | Limites acima do que a tela deixa digitar | 2.0.7 | `numero absurdo e recusado` |
| 8 | 2026-12-26 | segurança | Id negativo ou enorme se misturava com os avisos do app | Id fora da faixa é recusado | 2.0.7 | `id fora da faixa e recusado` |
| 9 | 2026-12-26 | segurança | Outro app abria a tela com a lista de hábitos | A tela só abre para um widget do Cadence | 2.0.7 | `outro app nao abre a lista de habitos pela escolha de widget` |
| 10 | 2026-12-26 | segurança | Outro app fazia os lembretes serem refeitos | Só avisos do Android valem | 2.0.7 | `so aviso do android refaz os lembretes` |

## Abertos
| Nº | Data | Tipo | Resultado errado | Resultado esperado |
|---|---|---|---|---|
