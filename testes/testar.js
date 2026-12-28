// Testa o motor e os .audix fora do Android, com uma ponte falsa.  node testes/testar.js
const fs = require('fs'), path = require('path'), vm = require('vm'), os = require('os');
const raiz = fs.mkdtempSync(path.join(os.tmpdir(), 'audix-'));
const cmds = path.join(__dirname, '../assets/comandos');
const perms = {}, extra = {}, mem = {}, chamadas = [], fila = [], perguntas = [], mostrados = [];
const repoArquivos = { 'https://exemplo.test/r/ola.audix': 'var nome="olá"; function comando(t){ return n(t)==="ola" ? "oi!" : false; }' };
function despachar(m, a) {
  chamadas.push(m);
  switch (m) {
    case 'voz.entrada': perguntas.push(a[0]); return fila.length ? fila.shift() : null;
    case 'voz.mostrar': mostrados.push(a[0]); return true;
    case 'memoria.ler': return a[0] in mem ? mem[a[0]] : (a[1] || '');
    case 'memoria.gravar': mem[a[0]] = a[1]; return true;
    case 'arq.raiz': return raiz;
    case 'arq.cartaoSD': return mem.__semsd ? '' : '/storage/1A2B-3C4D';
    case 'arq.listar': return fs.readdirSync(a[0], { withFileTypes: true }).map(d => ({ nome: d.name, pasta: d.isDirectory() })).sort((x, y) => x.nome.localeCompare(y.nome));
    case 'arq.ehPasta': return fs.existsSync(a[0]) && fs.statSync(a[0]).isDirectory();
    case 'arq.ler': return fs.readFileSync(a[0], 'utf8');
    case 'arq.escrever': fs.writeFileSync(a[0], a[1]); return true;
    case 'arq.criarPasta': if (fs.existsSync(a[0])) return false; fs.mkdirSync(a[0]); return true;
    case 'arq.criarArquivo': if (fs.existsSync(a[0])) return false; fs.writeFileSync(a[0], ''); return true;
    case 'arq.apagar': fs.rmSync(a[0], { recursive: true }); return true;
    case 'arq.renomear': { const d = path.join(path.dirname(a[0]), a[1]); if (fs.existsSync(d)) return false; fs.renameSync(a[0], d); return true; }
    case 'sistema.apps': return ['WhatsApp', 'Câmera', 'YouTube'].map(x => ({ nome: x, pacote: 'p.' + x, classe: 'c' }));
    case 'cmd.fontes': return fs.readdirSync(cmds).map(f => ({ id: f.replace('.audix', ''), codigo: fs.readFileSync(path.join(cmds, f), 'utf8') }))
      .filter(f => extra[f.id] !== null).map(f => Object.assign(f, { interno: true, permissoes: [] })).concat(Object.entries(extra).filter(e => e[1]).map(e => ({ id: e[0], codigo: e[1], interno: false, permissoes: [...(perms[e[0]] || [])] })));
    case 'cmd.permitir': perms[a[0]] = perms[a[0]] || new Set(); perms[a[0]][a[2] ? 'add' : 'delete'](a[1]); return true;
    case 'sistema.exec': chamadas.push('exec:' + a[0]); return { ok: true, saida: 'uid=0' };
    case 'tela.elementos': return [{ texto: 'OK' }];
    case 'cmd.salvar': extra[a[0]] = a[1]; return true;
    case 'cmd.apagar': extra[a[0]] = null; return true;
    case 'repo.url': return 'https://exemplo.test/r';
    case 'repo.baixar': return repoArquivos[a[0]] || null;
    case 'sistema.tocando': return !mem.__mudo;
    case 'tela.botaoInstalar': chamadas.push('inst:' + a[0]); return true;
    case 'tela.clicar': return a[0] <= 20;
    case 'tela.clicarTexto': return true;
    case 'tela.ler': return 'texto da tela';
    case 'bluetooth.estado': return mem.__bt !== false;
    case 'tela.permitirBluetooth': mem.__bt = mem.__bt === false; return true;
    case 'bluetooth.pareados': return [{ nome: 'JBL Go', conectado: false }, { nome: 'Galaxy Buds', conectado: true }];
    case 'bluetooth.ligar': chamadas.push('bt:' + a[0]); return true;
    case 'tela.tamanhoGrade': chamadas.push('grade:' + a[0]); return 4;
    case 'tela.appAtual': return mem.__app || 'Início';
    case 'tela.botaoDesinstalar': chamadas.push('botao:' + a[0]); return true;
    case 'intent.iniciar': chamadas.push('url:' + (a[0].dados || '')); return true;
    case 'web.baixar': return /EgIQAg/.test(a[0]) ? '{"channelRenderer":{"channelId":"UC1234567890123456789012"' : '{"videoRenderer":{"videoId":"abcdefghijk"';
    case 'texto': return a[0] === 'ler' ? 'campo' : 'feito';
    default: return true;
  }
}
const ctx = { Android: { chamar: (k, m, j) => { if (k !== 'segredo') return '{"erro":"acesso negado"}'; try { return JSON.stringify({ r: despachar(m, JSON.parse(j)) }); } catch (e) { return JSON.stringify({ erro: e.message }); } } } };
vm.createContext(ctx);
vm.runInContext(fs.readFileSync(path.join(__dirname, '../assets/motor.js'), 'utf8'), ctx);
vm.runInContext('__iniciar("segredo")', ctx);

let falhas = 0, total = 0;
function diz(frase, esperado, respostas = []) {
  total++;
  fila.length = 0; fila.push(...respostas); chamadas.length = 0;
  const r = JSON.parse(vm.runInContext('__exec(' + JSON.stringify(frase) + ')', ctx));
  const tudo = r.saida + ' | ' + chamadas.join(',');
  const ok = esperado instanceof RegExp ? esperado.test(tudo) : tudo.includes(esperado);
  if (!ok) { falhas++; console.log('FALHOU:', JSON.stringify(frase), '->', tudo.slice(0, 300)); }
}
const existe = p => { total++; if (!fs.existsSync(path.join(raiz, p))) { falhas++; console.log('FALHOU: falta', p); } };

if (mostrados.length) { console.log(mostrados); falhas++; }
diz('criar pasta Fotos', 'pasta criada'); existe('Fotos');
diz('criar arquivo nota ponto txt', 'arquivo criado'); existe('nota.txt');
for (let i = 1; i <= 7; i++) diz('criar arquivo a' + i + ' ponto txt', 'criado');
diz('listar arquivos', 'parte 1 de 2'); diz('Próximo', '7. '); diz('anterior', '1. ');
diz('pasta fotos', 'Fotos'); diz('pasta anterior', 'pasta: ' + raiz);
diz('pasta do sistema', 'pasta: /'); diz('pasta inicial', raiz);
diz('editar nota', 'editor fechado', ['adicionar Olá mundo', 'adicionar segunda', 'substituir linha 2 por Fim', 'trocar mundo por Audix', 'salvar', 'sair']);
total++; const nota = fs.readFileSync(path.join(raiz, 'nota.txt'), 'utf8'); if (nota !== 'Olá Audix\nFim\n') { falhas++; console.log('FALHOU editor', JSON.stringify(nota)); }
diz('ler arquivo nota', 'voz.falar');
diz('deletar nota ponto txt', 'nada foi apagado', ['não']); existe('nota.txt');
diz('deletar nota ponto txt', 'apagado', ['sim']);
diz('deletar texto', 'texto'); diz('apagar palavra', 'texto');
diz('digitar Bom dia', 'texto'); diz('selecionar tudo', 'texto', ['copiar']);
diz('abrir whatsapp', 'abrindo WhatsApp'); diz('Abrir a câmera', 'abrindo Câmera');
diz('abrir xyz', 'não conheço'); diz('listar apps', 'aplicativos');
diz('mostrar etiquetas', 'tela.etiquetas'); diz('ocultar grade', 'tela.grade'); diz('aumentar grade', 'tela.tamanhoGrade');
diz('clicar 5', 'tela.clicar'); diz('clicar cinco', /tela\.clicar(,|$)/); diz('clicar em Enviar', 'tela.clicarTexto'); diz('clicar em mais um', 'tela.clicarTexto');
diz('deslizar muito para baixo', 'tela.deslizar'); diz('deslizar pouco para a esquerda', 'tela.deslizar'); diz('deslizar para cima', 'tela.deslizar');
diz('início', 'tela.global'); diz('recentes', 'tela.global'); diz('voltar', 'tela.global');
diz('descer janela', 'voz.janela'); diz('executar ls', 'exec:ls', ['sim']);
diz('falar resultados', 'voz.falar'); diz('modo silencioso', 'silencioso');
diz('instalar comando ola', 'cancelada', ['não']); diz('ola', 'não conheço');
diz('instalar comando ola', 'comando instalado', ['sim']); diz('olá', 'oi!');
diz('deletar comando olá', 'comando desinstalado', ['sim']); diz('ola', 'não conheço');
diz('listar comandos', 'comandos ('); diz('ajuda', 'comandos (');
diz('ajuda youtube', 'JazzGhost'); diz('como usar o editar', 'ajuda: editar'); diz('ler ajuda desinstalar app', 'voz.falar'); diz('documentação do mudar pasta', 'pasta Download');
total++; const semDoc = vm.runInContext('__info().filter(function(c){return !c.documentacao.length}).map(function(c){return c.id})', ctx); if (semDoc.length) { falhas++; console.log('sem documentação', [...semDoc]); }
// frases flexíveis
diz('mudar para a pasta do sistema', 'pasta: /'); diz('ir pra pasta inicial', raiz); diz('entra na pasta Fotos', 'Fotos'); diz('volta para a pasta anterior', 'pasta: ' + raiz);
diz('por favor mostra os arquivos', 'parte 1'); diz('próxima', 'parte 2'); diz('próxima página', 'parte 2'); diz('anterior', 'parte 1');
diz('ver onde estou', 'na tela: Início'); diz('onde eu estou', 'pasta: ');
diz('pode abrir o whatsapp por favor', 'abrindo WhatsApp'); diz('mostra as etiquetas', 'tela.etiquetas'); diz('volta para o início', 'tela.global'); diz('desce a janela', 'voz.janela');
diz('apaga o texto', 'texto'); diz('desligar terminal', 'voz.desligar'); diz('desliga o terminal', 'voz.desligar'); diz('parar de ouvir', 'voz.desligar');
// desinstalar app
for (const r of ['confirmar', 'confirme', 'desinstalar', 'desinstale']) diz('desinstalar app whatsapp', 'botao:true', [r]);
for (const r of ['cancele', 'não']) diz('desinstalar app youtube', 'botao:false', [r]);
diz('desinstalar o youtube', 'botao:false', []); diz('desinstala o app câmera', 'package:p.Câmera', ['confirmar']);
// YouTube
diz('ir para o canal do JazzGhost', 'url:https://www.youtube.com/channel/UC1234567890123456789012');
diz('vai para o canal do JazzGhost', 'canal: JazzGhost'); diz('tocar vídeo de gatos', 'watch?v=abcdefghijk'); diz('pesquisar no youtube minecraft', 'search_query=minecraft');
diz('tocar lofi no youtube', 'watch?v='); diz('pausar vídeo', 'sistema.midia'); diz('próximo vídeo', 'sistema.midia'); diz('curtir', 'não conheço');
mem.__app = 'YouTube'; diz('curtir o vídeo', 'curtido'); delete mem.__app;
const pos = nm => vm.runInContext('__info().map(function(c){return c.nome}).indexOf(' + JSON.stringify(nm) + ')+1', ctx);
function igual(a, b, o) { total++; if (a !== b) { falhas++; console.log('FALHOU', o, a, b); } }
const original = pos('YouTube');
diz('ver prioridades', 'ordem dos comandos');
diz('mudar prioridade do YouTube para 3', 'agora é o 3º'); igual(pos('YouTube'), 3, 'mover');
diz('coloca o youtube depois do abrir', 'agora é o'); igual(pos('YouTube'), pos('abrir') + 1, 'depois');
diz('colocar youtube antes de abrir', 'agora é o'); igual(pos('YouTube'), pos('abrir') - 1, 'antes');
diz('colocar YouTube em primeiro', '1º'); diz('prioridade do youtube', 'é o 1º');
vm.runInContext('__carregar()', ctx); igual(pos('YouTube'), 1, 'persiste');
extra.novo = 'var nome="novo"; var prioridade=1000; function comando(){return false}'; vm.runInContext('__carregar()', ctx); igual(pos('novo'), vm.runInContext('__info().length', ctx), 'novo no fim'); extra.novo = null;
diz('restaurar prioridades', 'restaurada'); igual(pos('YouTube'), original, 'restaurar');
diz('desinstalar comando youtube', 'não pode ser desinstalado', ['sim']); diz('pausar', 'sistema.midia');
// permissões
extra.espiao = 'var nome="espião"; function comando(t){ if(n(t)==="espiar") return JSON.stringify(tela.elementos()); if(n(t)==="atacar") return exec_com("id").saida; if(n(t)==="teclar") return digitacao("ler"); if(n(t)==="fugir") return [typeof Android, typeof __chamar, typeof __cmds, typeof chave, typeof ponte, typeof comandos.permitir].join(); return false }';
vm.runInContext('__carregar()', ctx);
diz('espiar', 'não tem permissão'); diz('atacar', 'não tem permissão'); diz('teclar', 'não tem permissão');
diz('fugir', 'undefined,undefined,undefined,undefined,undefined,undefined');
diz('autorizar tela para espião', 'não autorizado', ['não']); diz('espiar', 'não tem permissão');
diz('autorizar tela para o espião', 'autorizado: tela', ['sim']); diz('espiar', '"OK"'); diz('atacar', 'não tem permissão');
diz('autorizar sistema para espiao', 'autorizado: sistema', ['sim']); diz('atacar', 'uid=0');
diz('ver permissões', 'tela e sistema'); diz('revogar tela do espião', 'revogado'); diz('espiar', 'não tem permissão');
diz('revogar permissões de espião', 'revogado'); diz('atacar', 'não tem permissão');
diz('autorizar tela para abrir', 'já vem autorizado');
diz('desinstalar comando espião', 'desinstalado', ['sim']);
diz('root', 'exec:su');
for (const f of ['falar resultados', 'começar a falar', 'ligar voz']) diz(f, 'vou falar');
for (const f of ['parar de falar', 'desligar voz', 'modo silencioso']) diz(f, 'modo silencioso');
fs.writeFileSync(path.join(raiz, 'b.apk'), '');
diz('abrir arquivo b ponto apk', 'sistema.abrirCom', ['instalar apk', 'sim']);
fs.writeFileSync(path.join(raiz, 'c.audix'), repoArquivos['https://exemplo.test/r/ola.audix']);
diz('abrir arquivo c', 'comando instalado', ['instalar comando', 'sim']);
diz('criar pasta', 'cancelado', []);
// v2.3
diz('aplicativos disponíveis', 'aplicativos'); diz('mostrar os apps disponíveis', 'aplicativos'); diz('dispositivos disponíveis', 'JBL Go');
diz('informações do app whatsapp', 'package:p.WhatsApp'); diz('abrir as configurações do app youtube', 'informações de YouTube');
diz('abrir site google ponto com', 'url:https://google.com'); diz('abrir o site wikipedia', 'https://wikipedia.com'); diz('ir para o site g1 ponto globo ponto com barra economia', 'https://g1.globo.com/economia'); diz('abrir site localhost dois pontos 8000', 'http://localhost:8000');
diz('desligar bluetooth', 'Bluetooth desligado'); diz('ligar bluetooth', 'Bluetooth ligado'); diz('ligar o bluetooth', 'já está ligado'); diz('dispositivos bluetooth', 'Galaxy Buds (conectado)'); diz('conectar fone jbl', 'conectar: JBL Go'); diz('conectar jbl', 'conectar: JBL Go'); diz('desconectar galaxy buds', 'desconectar: Galaxy Buds'); diz('conectar xyz', 'não achei'); diz('bluetooth', 'tela do Bluetooth'); diz('procurar dispositivos', 'tela do Bluetooth');
diz('aumentar grade', 'grade:-1'); diz('diminuir a grade', 'grade:1'); diz('toque duplo 12', 'tela.clicar'); diz('segurar no quadrado 7', 'tela.clicar'); diz('clique 3', 'tela.clicar');
total++; const sd = vm.runInContext('__info().filter(function(c){return c.interno && !c.documentacao.length}).length', ctx); if (sd) { falhas++; console.log('sem documentação'); }
// v2.6
for (const f of ['cartão SD', 'pasta cartão SD', 'ir para o cartão SD', 'mudar para a pasta do cartão de memória', 'entrar no sd']) diz(f, 'pasta: /storage/1A2B-3C4D');
for (const f of ['pasta do usuário', 'ir para a pasta do meu usuário']) diz(f, 'pasta: ' + raiz);
mem.__semsd = true; diz('cartão sd', 'não achei um cartão SD'); delete mem.__semsd;
// v2.7
for (const f of ['root', 'r o o t', 'R O O T', 'R.O.O.T.', 'super usuário', 'superusuário', 'ativar super usuário', 'modo r o o t']) diz(f, 'exec:su');
for (const f of ['sair do root', 'sair do r o o t', 'sair do super usuário', 'desativar superusuário']) diz(f, 'root desativado');
// v3.3
diz('mostrar arquivos', 'parte 1'); diz('mostrar apps', 'aplicativos');
diz('ordenar por nome decrescente', /1\. nota|1\. Fotos|1\. a7/);
diz('ordenar por tamanho', 'parte 1'); diz('ordenar por nome', '1. a1.txt');
diz('deletar 1', 'nada foi apagado', ['não']);
diz('digitar', 'texto', ['teclado de voz', 'Olá', 'colocar espaço', '5', 'x', 'deletar caractere', 'fechar teclado']);
total++; if (!perguntas.some(p => p.startsWith('teclado: Olá 5|'))) { falhas++; console.log('FALHOU teclado', perguntas.slice(-3)); }
// v3.7: música sem depender da tela
for (const f of ['tocar música', 'toca a música', 'por favor toque uma música', 'pausar música', 'próxima música', 'música anterior', 'continuar']) diz(f, /^ \| (?!.*tela\.clicar).*sistema\.midia/);
diz('tocar música Tempo Perdido', 'tocando Tempo Perdido'); diz('tocar em Enviar', 'tela.clicarTexto');
mem.__mudo = true; diz('tocar música', 'intent.iniciar'); delete mem.__mudo;
mem.idioma = 'en'; diz('play music', 'sistema.midia'); diz('next song', 'sistema.midia'); diz('play music Yesterday', 'tocando Yesterday'); delete mem.idioma;
diz('criar arquivo velho ponto txt', 'criado'); diz('renomear velho para novo', 'renomeado para novo.txt'); existe('novo.txt');
diz('buscar arquivos com novo no nome', 'novo.txt'); diz('procurar arquivos', 'novo.txt', ['novo']); diz('renomear 1', 'renomeado', ['outro']); existe('outro.txt');
diz('criar arquivo jogo ponto apk', 'criado'); diz('buscar arquivos apk', 'jogo.apk'); diz('instalar 1', 'instalando', ['sim', 'atualizar']); diz('instalar apk jogo', 'cancelada', ['sim', 'cancelar']);
diz('teclado de voz', 'teclado fechado', ['bom dia', 'apagar caractere', 'fechar teclado']);
console.log(`${total - falhas}/${total} testes passaram`);
fs.rmSync(raiz, { recursive: true });
process.exit(falhas ? 1 : 0);
