# audix — terminal por voz

## Instalar (Android 8 ou mais novo)
1. Instale o `audix.apk` (permita "instalar apps desconhecidos"). Se o Play Protect avisar, é porque o app é assinado por você e não vem da loja.
2. Abra o audix e libere, um a um: microfone, aparecer sobre outros, arquivos, acessibilidade.
3. Acessibilidade bloqueada ("configuração restrita", Android 13+): Informações do app > ⋮ > Permitir configurações restritas.
4. Toque em LIGAR TERMINAL. O reconhecimento de voz usa o serviço do Google (precisa estar ativo).

## Formato de um .audix (JavaScript)
```js
var nome = "lanterna";                 // obrigatório
var descricao = "o que faz";
var prioridade = 50;                   // menor = testado antes
function comando(texto) {              // obrigatório
  var r = resto(texto, "repetir");
  if (r === null) return false;        // recusa: passa para o próximo
  voz.falar(r);
  return true;                         // ou um texto com o resultado
}
var funcoes = {};                      // chamadas por outros: usar("lanterna").x()
var abre = [".abc"];                   // opcional: extensões que abre
function abrirArquivo(caminho) {}      // opcional
function aoResultado(saida, ok) {}     // opcional: roda após todo comando
```
O nome do arquivo é o identificador do comando.

## API
- `entrada(pergunta)`, `confirmar(pergunta)`, `resto(texto, regex sem acentos)`, `n(texto)`, `numero(texto)`
- `voz.falar/mostrar/janela("subir"|"descer"|"ocultar"|"mostrar")/desligar`
- `tela.global/etiquetas/grade/tamanhoGrade/clicar/clicarTexto/deslizar/ler`
- `digitacao("digitar"|"apagarTudo"|"apagarPalavra"|"apagarSelecao"|"selecionar"|"tudo"|"copiar"|"colar"|"recortar"|"enter"|"ler", valor)`
- `arq.raiz/listar/ler/escrever/existe/ehPasta/criarPasta/criarArquivo/apagar`
- `sistema.shell/root/sairRoot/apps/abrirApp/abrirCom/volume`
- `intent.iniciar/transmitir({acao, dados, tipo, pacote, classe, extras})`
- `memoria.ler/gravar`, `repo.url/baixar`, `usar(nome)`, `comandos.listar/instalar/apagar`

## Repositório
Qualquer pasta acessível por https (ou o link de um repositório GitHub), com os .audix e, opcionalmente, um `index.json`:
`[{"nome": "lanterna", "arquivo": "lanterna.audix"}]`

**Instale só comandos em que você confia:** um .audix tem acesso à tela, aos arquivos e ao shell (e root, se ativo).

## Falar com o audix
"ajuda" lista os comandos. "desligar terminal" para de ouvir (religue no microfone ou na notificação).
"cancelar" interrompe um comando que está esperando resposta (no editor, sai sem salvar).
"falar resultados" liga a leitura em voz alta, inclusive das perguntas.

## Recompilar
Passo a passo em [COMPILAR.md](COMPILAR.md).
Defina a senha em `AUDIX_KS_PASS` e rode `./compilar.sh`. Guarde o `audix.keystore` e a senha: eles são necessários para atualizar o app sem desinstalar.

## Teste dos comandos
`node testes/testar.js`

## Versão 2
- `var documentacao = [ "linha", ... ];` em cada .audix (JSON válido, fechando com `];` em uma linha própria). Aparece em "ajuda NOME" e ao tocar no comando no app.
- Novas funções: `tela.appAtual()`, `sistema.midia("tocar"|"pausar"|"proxima"|"anterior")`, `web.baixar(url https)`, `voz.janela("topo"|"restaurar")`.
- Abrir um arquivo .audix com o audix instala o comando (depois de confirmar).
- Se a frase não for reconhecida, o motor tenta de novo sem pedidos educados e artigos, com o verbo no infinitivo.

## Prioridade
`var prioridade` só define onde o comando entra na ordem (menor = antes). O usuário muda a ordem por voz
("ajuda prioridade") ou com ▲ ▼ no app. `comandos.mover(nome, posição)` e `comandos.restaurarOrdem()`.

## Permissões (v2.2)
Comandos instalados pelo usuário só usam `tela.*` / `digitacao` com a permissão **tela**, e `exec_com` / `sistema.shell|root`
com a permissão **sistema**. Autorize por voz ("autorizar tela para NOME") ou no app (toque no nome > Permissões).
Mudou o arquivo, a permissão cai. Os comandos originais já vêm autorizados e não podem ser desinstalados nem substituídos.
Limite: todos os .audix rodam no mesmo motor JavaScript; a permissão não é uma sandbox contra código feito para burlá-la.

### API de tela
`tela.elementos()` → [{texto, id, classe, clicavel, editavel, marcado, rolavel, x, y, largura, altura}],
`tela.ler()`, `tela.appAtual()`, `tela.tamanho()`, `tela.clicarTexto(t)`, `tela.clicarId(id)`, `tela.clicarXY(x,y)`,
`tela.segurarXY(x,y)`, `tela.deslizar("cima"|"baixo"|"esquerda"|"direita", 0.1–0.8)`, `tela.deslizarXY(x1,y1,x2,y2,ms)`, `tela.global("voltar"|...)`.

### exec_com
`var r = exec_com("ls /sdcard"); r.ok; r.saida;` — `exec_com("su")` ativa o root.

## v2.3
`bluetooth.estado/pareados/ligar(bool)`, `sistema.esperar(ms)`. Repositório: https, ou http apenas em localhost (o próprio aparelho).
