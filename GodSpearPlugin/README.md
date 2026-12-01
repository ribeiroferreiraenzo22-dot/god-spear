# GodSpearPlugin — projeto-fonte

Plugin Paper em desenvolvimento para as relíquias personalizadas do servidor.

## Estado honesto

Este ZIP contém **código-fonte**, não um `.jar` compilado. A versão atual ainda não foi compilada nem testada contra a API Paper 26.2. O ambiente de trabalho tem Java 21 e não tem Maven instalado; o `pom.xml` está configurado para Java 25 e Paper 26.2.

As habilidades de dano, ataques contra jogadores e criaturas hostis foram substituídas por efeitos visuais, mobilidade ou efeitos defensivos. O plugin não implementa ataques ofensivos.

## O que existe no código neste momento

- Itens identificados por PersistentDataContainer e entregues por `/godspear give <jogador> <tipo>`.
- `Unbreakable` nos itens e tentativa de aplicar Lunge III (depende da disponibilidade na API-alvo).
- Efeitos passivos básicos para Speed, Emerald, Blood (adaptada para resistência), Saturation, Void, Whiter e God.
- Ativações visuais/defensivas para Emerald, Blood, Saturation, Heart e Sculk.
- Dash para Speed e God; o Super Dash da God é acionado pelo evento de troca de mão (tecla F no controle padrão do Minecraft).
- Cavalo temporário para Void.
- Efeito visual de caveira/partículas para Whiter, sem projétil ofensivo.
- Aviso global `Unknow crafted a Mace` ao craftar uma Mace vanilla.
- Sugestões de tab-completion para o comando administrativo.

## Referência visual recebida

O usuário enviou uma imagem 3x3 das relíquias. A Speed Spear foi identificada como a lança ciano no canto inferior esquerdo; a One Mace é o item metálico central; a God Spear é o resultado arco-íris. As outras sete cores ainda não foram associadas a nomes. Detalhes em `docs/visual-reference.md`.

## Pontos ainda não concluídos

- Visuais personalizados iguais ao print: ainda precisam de resource pack/modelos e associação final das cores aos nomes. A Speed Spear foi confirmada como a lança ciano no canto inferior esquerdo; a One Mace é o item cinza central; a God Spear é arco-íris.
- A receita da God Spear fica fora deste plugin, pois será criada pelo usuário com Custom Recipe.
- O evento de troca de mão do Bukkit/Paper corresponde à ação padrão da tecla F no Minecraft; clientes com controles personalizados podem usar outra tecla.
- TAB atualmente usa cores nomeadas simples, não um gradiente arco-íris real para God.
- Revisão de compatibilidade, compilação e testes em servidor continuam pendentes.

## Comandos

`/godspear give <jogador> <speed|emerald|blood|saturation|heart|sculk|void|whiter|god>`

Requer permissão `godspear.admin` (por padrão, operadores).

## Instalação

Quando houver um `.jar` compilado e testado, ele será colocado na pasta `plugins` de um servidor Paper compatível. Não coloque este ZIP diretamente na pasta `plugins`.

## Revisão técnica desta etapa

Na revisão estática do código foram identificados pontos que precisam ser corrigidos antes de qualquer teste real:

- O sistema que altera vida máxima precisa preservar/restaurar o valor original com segurança quando o jogador troca de mundo, sai ou perde a relíquia.
- O evento de craft da Mace precisa ser validado com crafting normal e shift-click para evitar mensagens repetidas inesperadas.
- O comando de entrega deve validar quantidade de argumentos e permissões também no executor, não depender apenas do `plugin.yml`.
- A implementação atual não cria texturas/modelos 3D; nomes coloridos e ícones vanilla ainda não reproduzem a imagem enviada.
- A troca de mão corresponde à tecla F no controle padrão; configurações personalizadas do cliente podem alterar essa tecla.

Estes itens são pendências de desenvolvimento, não funcionalidades testadas.

## Correções feitas nesta etapa

- O comando `/godspear` agora verifica a permissão `godspear.admin` também dentro do executor e responde com a sintaxe de uso quando os argumentos estão incorretos.
- A vida máxima passiva agora parte do valor-base original registrado do jogador, em vez de assumir sempre 20 pontos. Isso evita sobrescrever configurações de vida do servidor quando nenhuma relíquia concede corações extras.

Essas são correções por inspeção do código-fonte. Ainda precisam de compilação e teste dentro de um servidor Paper.


## Revisão adicional

- O anúncio global da One Mace agora ignora eventos de craft que já estejam cancelados por outro plugin. O texto continua exatamente `Unknow crafted a Mace`, em vermelho escuro.
- A Speed Spear concede Speed II enquanto estiver no inventário, conforme a descrição original.

Estas mudanças foram feitas por inspeção do código. A compilação e o comportamento em servidor ainda não foram verificados.

### God Spear — integração das habilidades de suporte
A ativação da God Spear combina habilidades não ofensivas das relíquias: conserta a armadura, restaura fome e saturação, recupera vida, concede Resistência temporária e invoca o cavalo. O cavalo dura até 2 minutos; a recarga da habilidade é de 10 segundos. Habilidades que causariam dano ou comandariam criaturas para atacar continuam substituídas por efeitos visuais/defensivos.


### Revisao de eventos e recargas
- A ativacao por clique agora considera somente a mao principal, evitando acionamento duplicado em interacoes com as duas maos.
- O Super Dash da God Spear (tecla de troca de mao como aproximacao da tecla F) possui recarga separada da habilidade de suporte ativada com SHIFT + clique direito.
- A habilidade de suporte da God Spear nao consome mais a recarga do Super Dash.
- Esta revisao foi feita no codigo-fonte; ainda depende de compilacao e teste em um servidor Paper compativel.


### Recarga padronizada das habilidades
- Todas as habilidades ativas das lanças, acionadas com SHIFT + clique direito, agora compartilham uma recarga de 10 segundos por jogador e por lança.
- O Super Dash separado da God Spear também tem recarga de 10 segundos.
- Removidas recargas antigas diferentes (incluindo 2 minutos para invocar o cavalo e o limite antigo da habilidade visual Whiter); a duração temporária do cavalo continua sendo de até 2 minutos.
- Efeitos passivos enquanto a lança está no inventário não recebem recarga, pois não são habilidades ativadas manualmente.
- Alteração feita no código-fonte; ainda precisa de compilação e teste real no Paper 26.2.


### Revisão do sistema de recarga
- Todas as habilidades ativadas usam uma constante única de 10 segundos.
- O Super Dash da God Spear mantém uma recarga independente de 10 segundos.
- As recargas são controladas por jogador e por habilidade, sem uma habilidade bloquear outra.
- A medição usa relógio monotônico e os registros expirados são limpos periodicamente.
- Ainda é necessário compilar com Java 25 e testar no Paper 26.2.

### Limpeza de estado e ajuste defensivo
- Ao sair, o jogador tem a vida-base restaurada e seus registros temporários de vida/recarga são removidos, evitando acumular dados de jogadores que já desconectaram.
- No End, a Void Spear agora também concede Resistência I como substituto defensivo da Força II solicitada; não adiciona dano de combate.
- Ao desligar o plugin, os mapas temporários são limpos após restaurar os jogadores online.
- Alterações revisadas no código-fonte; ainda sem compilação/teste em Paper.


### Passivas da Sculk e Saturation
- A Sculk Spear agora concede Speed I, Invisibilidade e Resistência quando o jogador está no bioma Deep Dark. O efeito de Força foi mantido fora da implementação por ser uma habilidade de combate.
- A Saturation Spear agora restaura fome e saturação após o evento de alimentação ser concluído, verificando novamente se o jogador ainda possui a lança.
- São alterações no código-fonte revisadas estaticamente; compilação e testes no Paper continuam pendentes.

## Ajuste da Saturation Spear
- A habilidade SHIFT + botão direito agora mantém Saturation por 3 minutos (3600 ticks), além de preencher fome e saturação ao ativar.
- O efeito passivo agora é acionado quando o jogador realmente consome comida: fome e saturação são preenchidas após comer.
- Mudanças normais no nível de fome não são mais anuladas pela lança; assim, o efeito passivo não impede a fome de cair fora do uso da habilidade.


### Mensagens de recarga
- Quando uma habilidade ainda estiver em recarga, o jogador recebe o tempo restante arredondado para cima em segundos.
- A mensagem usa a recarga individual da habilidade; o Super Dash da God Spear continua independente das demais.

### Montaria temporaria
- O cavalo invocado agora aparece selado e o jogador já monta nele automaticamente.
- Quando o cavalo morre, seu registro é removido do controle de montarias ativas.
- O limite de um cavalo temporário por jogador e a duração máxima de dois minutos continuam iguais.
- Alteração revisada no código-fonte; ainda depende de compilação e teste em Paper 26.2.


### Passiva herdada pela God Spear
- A God Spear agora também ativa a restauração de fome e saturação depois que o jogador come, herdando a passiva da Saturation Spear.
- A restauração continua vinculada ao evento de alimentação; a lança não congela a barra de fome durante o jogo normal.
- Ajuste feito no código-fonte e ainda pendente de compilação/teste em Paper 26.2.


### Controle da montaria
- O cavalo temporario agora e domado antes de receber o dono, para permitir que o jogador o controle.
- Se o servidor impedir que o jogador monte, o cavalo e removido e uma mensagem e exibida, evitando deixar uma montaria inutilizada.
- A duracao maxima permanece em 2 minutos (2400 ticks); a recarga da habilidade permanece em 10 segundos.


### Revisão do acionamento do Super Dash
- Corrigida a documentação e o comentário do evento: no Minecraft com controles padrão, a troca de mão é acionada pela tecla F (não Q).
- O Super Dash continua com recarga independente de 10 segundos.
- O cavalo invocado continua com duração máxima de 2 minutos (2400 ticks); esse tempo é duração, não recarga.


### Visual arco-íris da God Spear
- O nome do item God Spear agora usa cores RGB em sequência, criando um efeito arco-íris no texto.
- O nome do jogador na lista TAB também usa a sequência arco-íris enquanto a God Spear estiver no inventário.
- Isso colore o texto; o modelo/ícone do tridente continua dependendo de um pacote de recursos para ter textura arco-íris.

### Revisão final do código-fonte desta entrega
- O reparo de armadura foi ajustado para usar a interface `Damageable`, evitando chamar `setDamage` diretamente em `ItemMeta` genérico.
- A prioridade de cores no TAB foi simplificada: God Spear mantém o gradiente arco-íris; quando ela não está no inventário, a cor da primeira lança reconhecida é aplicada.
- As habilidades ativas continuam com recarga de 10 segundos por jogador e por habilidade.
- O cavalo invocado continua com duração máxima de 2 minutos.

**Estado real:** esta é uma revisão estática do código-fonte. Não foi possível gerar o `.jar` neste ambiente porque ele tem apenas Java 21 e não possui Maven; o projeto exige Java 25 e a API Paper 26.2. Portanto, ainda não posso afirmar que compila ou que foi testado no servidor.

### Como compilar em um ambiente com Java 25 e Maven
Na pasta do projeto, execute:

```bash
mvn clean package
```

Se a compilação terminar sem erros, o arquivo será criado em `target/GodSpearPlugin-0.1.0.jar`. Coloque esse `.jar` na pasta `plugins` do servidor Paper e reinicie o servidor.

### Revisao adicional de inventario e efeitos
- A verificacao de reliquias agora inclui tambem a mao secundaria (off-hand).
- A renovacao de efeitos passivos evita substituir um efeito mais forte ou com duracao maior aplicado por outro plugin ou pelo proprio jogo.
- Estas alteracoes foram feitas por revisao estatica; a compilacao e o teste real ainda dependem de Java 25, Maven e Paper 26.2.
