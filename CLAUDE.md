> **REGRA PERMANENTE DE SEGURANÇA:** antes de escrever, alterar ou revisar qualquer código, leia `SEGURANCA.md` inteiro e cumpra o checklist dele. Nenhuma feature é considerada pronta sem passar pelo portão de segurança (antes, durante e depois) e sem a suíte completa de testes de segurança verde. Isso vale para toda tarefa, mesmo quando ninguém pedir.

# Cadence

App Android de hábitos do Gabriel, que está aprendendo a programar: código simples, que ele consiga explicar.

- Mudança grande, função nova e correção de bug (com o seu teste) vão por pull request, e o Merge é do Gabriel, ou do assistente quando ele autorizar explicitamente. Coisa menor, como teste avulso, texto ou troca de imagem, vai direto (regra dele, 26/12/2026).
- Quem decide é o Gabriel: apresentar as opções com prós e contras antes de mudar.
- Todo bug entra no `BUGS.md` e numa issue com o mesmo número: escrever o teste, ver falhar, corrigir, ver passar, manter o teste. **Antes de escrever em qualquer um dos dois, leia as regras do `BUGS.md`:** falha de segurança só depois de corrigida, e nunca com dado pessoal.
- O nome interno `com.gabrielneto.cadence` nunca muda sem o ok dele.
- Chave de assinatura, senhas, `local.properties` e a ponte com o Claude nunca entram neste repositório.
- Nada vai ao público sem o ok dele.
