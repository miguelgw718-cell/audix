// Núcleo do audix: carrega os .audix e entrega a API a eles.
'use strict';
var __exec, __carregar, __iniciar, __info;
(function () {
var __cmds = [];
// a ponte e a chave ficam só aqui dentro: os comandos não as enxergam
var ponte = globalThis.Android, chave = null, ler = JSON.parse, escrever = JSON.stringify;
try { delete globalThis.Android; } catch (e) {}
globalThis.Android = undefined;
__iniciar = function (k) { if (chave === null) { chave = k; __carregar(); } };
__info = function () {
  return __cmds.map(function (c) { return { id: c.id, nome: __nome(c), documentacao: __doc(c), interno: c.interno }; });
};

var __T = null;
function __lingua() { return ponteCrua('memoria.ler', ['idioma', '']) || String((globalThis.navigator || {}).language || 'pt').slice(0, 2); }
function __coluna() { var l = __lingua(); return l === 'pt' ? -1 : l === 'es' ? 1 : 0; }
function __tab() {
  if (!__T) try { __T = ler(ponteCrua('cmd.traducao', [])); if (!__T.frases) throw 0; __T.frases.sort(function (a, b) { return b[0].length - a[0].length; }); }
    catch (e) { __T = null; return { nomes: {}, docs: {}, frases: [] }; }
  return __T;
}
// traduz linha por linha; o que os parênteses capturam (nomes, caminhos) não muda
function __linha(l, c, t) {
  if (/^\d+: /.test(l)) return l; // linha do arquivo no editor
  var p = t.padroes || [];
  for (var i = 0; i < p.length; i++) {
    var re = new RegExp('^(?:erro: )?' + p[i][0] + '$');
    if (p[i][0].indexOf('erro: ') === 0) re = new RegExp('^' + p[i][0] + '$');
    if (re.test(l)) return l.replace(re, p[i][c + 1]);
  }
  for (var j = 0; j < t.frases.length; j++) if (l.indexOf(t.frases[j][0]) === 0) return t.frases[j][c + 1] + l.slice(t.frases[j][0].length);
  return l;
}
function __dizer(s) {
  var c = __coluna(), t = __tab();
  if (c < 0 || typeof s !== 'string') return s;
  s = s.replace(/ — parte (\d+) de (\d+)/, c ? ' — parte $1 de $2' : ' — part $1 of $2').replace('\n(vazio)', c ? '\n(vacío)' : '\n(empty)');
  s = s.replace('(diga sim ou não)', c ? '(di sí o no)' : '(say yes or no)');
  // frases que ocupam mais de uma linha
  for (var i = 0; i < t.frases.length; i++) if (t.frases[i][0].indexOf('\n') >= 0 && s.indexOf(t.frases[i][0]) === 0) s = t.frases[i][c + 1] + s.slice(t.frases[i][0].length);
  s = s.replace('\nOu o nome de um app, ou "padrão"', c ? '\nO el nombre de una app, o "padrão"' : '\nOr an app name, or "padrão"');
  return s.split('\n').map(function (l) { return __linha(l, c, t); }).join('\n');
}
function __nome(c) { var k = __coluna(), v = c.interno && __tab().nomes[c.id]; return k >= 0 && v ? v[k] : k >= 0 && c.nomes[k ? 'es' : 'en'] || c.nome; }
function __doc(c) { var k = __coluna(), v = c.interno && __tab().docs[c.id]; return k >= 0 && v ? [v[k]] : c.documentacao.slice(); }
function __chamar(m, args) {
  if (/^voz\.(falar|mostrar|entrada)$/.test(m)) args = [__dizer(args[0])].concat(Array.prototype.slice.call(args, 1));
  return ponteCrua(m, args);
}
function ponteCrua(m, args) {
  var r = ler(ponte.chamar(chave, m, escrever(args)));
  if (r.erro !== undefined) throw new Error(r.erro);
  return r.r;
}
function __grupo(prefixo, antes) {
  return new Proxy({}, { get: function (_, nome) {
    return function () {
      if (antes) antes(nome);
      return __chamar((typeof prefixo === 'function' ? prefixo() : prefixo) + '.' + nome, Array.prototype.slice.call(arguments));
    };
  } });
}
var __CANCELADO = { cancelado: true };

var API = {
  falaDoEditor: function (t) { return __coluna() < 0 ? t : __aplicar(String(t).trim(), __regras.editor) || t; },
  intent: __grupo('intent'),
  memoria: __grupo('memoria'),
  repo: __grupo('repo'),
  web: __grupo('web'),
  bluetooth: __grupo('bluetooth'),
  voz: __grupo('voz'),
  // pede mais um comando de voz; "cancelar" interrompe o comando
  entrada: function (pergunta) {
    var r = __chamar('voz.entrada', [pergunta || '']);
    if (r !== null && /^(abrir )?(teclado de voz|voice keyboard|teclado por voz)[.!]?$/.test(API.n(r))) r = __teclado();
    if (r === null || /^cancel$/i.test(r.trim())) throw __CANCELADO;
    return r;
  },
  confirmar: function (pergunta) {
    return /^(sim|confirmar|confirmo|pode|yes|confirm|si)\b/.test(API.n(API.entrada(pergunta + ' (diga sim ou não)')));
  },
  // texto sem acentos e em minúsculas
  n: function (t) { return String(t).normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim(); },
  // se o texto começa com o padrão, devolve o que sobra (com acentos); senão null
  resto: function (t, padrao) {
    t = String(t).trim();
    var m = API.n(t).match(new RegExp('^(?:' + padrao + ')(?=\\s|$)'));
    return m ? t.slice(m[0].length).trim() : null;
  },
  numero: function (t) {
    var s = API.n(t || '');
    var d = s.match(/\d+/);
    if (d) return Number(d[0]);
    var u = { um: 1, uma: 1, dois: 2, duas: 2, tres: 3, quatro: 4, cinco: 5, seis: 6, sete: 7, oito: 8, nove: 9, dez: 10,
      onze: 11, doze: 12, treze: 13, quatorze: 14, catorze: 14, quinze: 15, dezesseis: 16, dezessete: 17, dezoito: 18,
      dezenove: 19, vinte: 20, trinta: 30, quarenta: 40, cinquenta: 50, sessenta: 60, setenta: 70, oitenta: 80, noventa: 90 };
    var total = null;
    s.split(/\s+/).forEach(function (p) { if (u.hasOwnProperty(p)) total = (total || 0) + u[p]; });
    return total;
  },
};

var COMANDOS = {
  listar: function () {
    return __cmds.map(function (c) {
      return { id: c.id, nome: __nome(c), descricao: __coluna() < 0 ? c.descricao : __doc(c)[0], documentacao: __doc(c), abre: c.abre,
        interno: c.interno, permissoes: c.permissoes.slice() };
    });
  },
  paraExtensao: function (ext) {
    return __cmds.filter(function (c) { return c.abre.indexOf(ext) >= 0 && c.abrirArquivo; }).map(function (c) { return c.nome; });
  },
  abrirCom: function (nome, caminho) {
    var c = __achar(nome);
    if (!c || !c.abrirArquivo) throw new Error('esse comando não abre arquivos');
    return c.abrirArquivo(caminho);
  },
  // lê o nome SEM executar o código: nada roda antes de a pessoa confirmar
  conferir: function (codigo) {
    var m = String(codigo).match(/\bvar\s+nome\s*=\s*(["'])(.*?)\1/);
    if (!m || !/function\s+comando\s*\(/.test(codigo)) throw new Error('um .audix precisa definir "nome" e a função "comando"');
    return { nome: m[2] };
  },
  instalar: function (id, codigo) { __chamar('cmd.salvar', [id, codigo]); __carregar(); },
  apagar: function (id) { __chamar('cmd.apagar', [id]); __carregar(); },
  // muda a ordem em que o comando é testado (posição começa em 1)
  mover: function (nome, posicao) {
    var c = __achar(nome);
    if (!c) throw new Error('não existe o comando ' + nome);
    var ids = __cmds.map(function (x) { return x.id; });
    ids.splice(ids.indexOf(c.id), 1);
    var p = Math.max(1, Math.min(ids.length + 1, Math.round(posicao)));
    ids.splice(p - 1, 0, c.id);
    __chamar('memoria.gravar', ['ordem', escrever(ids)]);
    __carregar();
    return p;
  },
  restaurarOrdem: function () { __chamar('memoria.gravar', ['ordem', '']); __carregar(); }
};

// comandos originais têm preferência: um instalado com o mesmo nome não toma o lugar deles
function __achar(nome) {
  var a = API.n(nome);
  var l = __cmds.filter(function (c) { var v = c.interno && __tab().nomes[c.id] || [];
    return [c.nome, c.id, c.nomes.en, c.nomes.es, v[0], v[1]].some(function (x) { return x && API.n(x) === a; }); });
  return l.filter(function (c) { return c.interno; })[0] || l[0];
}

// cada comando recebe a sua própria API, com as permissões dele
function __apiDe(meta) {
  function pode(p) { return meta.interno || meta.permissoes.indexOf(p) >= 0; }
  function exigir(p) {
    if (pode(p)) return;
    throw new Error('o comando ' + meta.nome + ' não tem permissão. Diga: autorizar ' + p + ' para ' + meta.nome);
  }
  var api = {};
  Object.keys(API).forEach(function (k) { api[k] = API[k]; });
  api.tela = __grupo('tela', function () { exigir('tela'); });
  api.digitacao = function (op, arg) { exigir('tela'); return __chamar('texto', [op, arg || '']); };
  api.sistema = __grupo('sistema', function (m) { if (m === 'shell' || m === 'root' || m === 'sairRoot') exigir('sistema'); });
  // sem a permissão "sistema", os arquivos também não usam o root
  api.arq = __grupo(function () { return pode('sistema') ? 'arq' : 'arqsem'; });
  api.exec_com = function (cmd) {
    exigir('sistema');
    var r = __chamar('sistema.exec', [String(cmd)]);
    r.toString = function () { return this.saida; };
    return r;
  };
  api.usar = function (nome) {
    var c = __achar(nome);
    if (!c) throw new Error('o comando "' + nome + '" não está instalado');
    return c.funcoes;
  };
  api.comandos = {};
  Object.keys(COMANDOS).forEach(function (k) { api.comandos[k] = COMANDOS[k]; });
  if (meta.interno) api.comandos.permitir = function (id, p, sim) { __chamar('cmd.permitir', [id, p, !!sim]); __carregar(); };
  return api;
}

function __compilar(f) {
  var meta = { id: f.id, nome: f.id, interno: f.interno, permissoes: f.permissoes || [] };
  var declarado = String(f.codigo).match(/\bvar\s+nome\s*=\s*(["'])(.*?)\1/);
  if (declarado) meta.nome = declarado[2];
  var api = __apiDe(meta), chaves = Object.keys(api);
  var fim = '\n;return {nome: typeof nome === "string" ? nome : null,' +
    'descricao: typeof descricao === "string" ? descricao : "",' +
    'documentacao: typeof documentacao === "undefined" ? [] : [].concat(documentacao),' +
    'prioridade: typeof prioridade === "number" ? prioridade : 50,' +
    'nomes: typeof nomes === "object" ? nomes : {},' +
    'comando: typeof comando === "function" ? comando : null,' +
    'funcoes: typeof funcoes === "object" ? funcoes : {},' +
    'abre: typeof abre === "object" ? abre : [],' +
    'abrirArquivo: typeof abrirArquivo === "function" ? abrirArquivo : null,' +
    'aoResultado: typeof aoResultado === "function" ? aoResultado : null};';
  var fn = Function.apply(null, chaves.concat([f.codigo + fim]));
  var c = fn.apply(null, chaves.map(function (k) { return api[k]; }));
  if (!c.nome || !c.comando) throw new Error('um .audix precisa definir "nome" e a função "comando"');
  c.id = f.id; c.interno = meta.interno; c.permissoes = meta.permissoes;
  return c;
}

__carregar = function () {
  if (chave === null) return;
  var lista = [];
  __chamar('cmd.fontes', []).forEach(function (f) {
    try { lista.push(__compilar(f)); }
    catch (e) { API.voz.mostrar('erro em ' + f.id + '.audix: ' + e.message); }
  });
  lista.sort(function (a, b) { return a.prioridade - b.prioridade || (a.id < b.id ? -1 : a.id > b.id ? 1 : 0); });
  __cmds = __ordenar(lista);
};

// Sem mudanças do usuário vale a prioridade. Com ordem salva, ela manda; comandos novos
// entram antes do primeiro que tenha prioridade maior que a deles.
function __ordenar(porPrioridade) {
  var salva = JSON.parse(__chamar('memoria.ler', ['ordem', '']) || '[]');
  if (!salva.length) return porPrioridade;
  var porId = {};
  porPrioridade.forEach(function (c) { porId[c.id] = c; });
  var r = salva.map(function (id) { return porId[id]; }).filter(Boolean);
  porPrioridade.forEach(function (c) {
    if (salva.indexOf(c.id) >= 0) return;
    var i = 0;
    while (i < r.length && r[i].prioridade <= c.prioridade) i++;
    r.splice(i, 0, c);
  });
  return r;
}

// ---------- teclado de voz ----------
function __teclado() {
  var buf = '';
  while (true) {
    var f = __chamar('voz.entrada', ['teclado: ' + buf + '|\nfechar teclado para terminar']);
    if (f === null) return null;
    var t = API.n(f).replace(/[.!?]+$/, '');
    if (/^(fechar (o )?teclado|close keyboard|cerrar teclado)$/.test(t)) return buf;
    if (/^((colocar |inserir )?espaco|(add |insert )?space|(poner )?espacio)$/.test(t)) buf += ' ';
    else if (/^(deletar|apagar|delete|borrar) (caractere|caracter|character|letra)$/.test(t)) buf = Array.from(buf).slice(0, -1).join('');
    else if (/^(deletar|apagar|delete|borrar) (palavra|word|palabra)$/.test(t)) buf = buf.replace(/\S*\s*$/, '');
    else { var num = API.numero(f); buf += num === null || num === undefined ? String(f).trim().replace(/[.!?]+$/, '') : String(num); }
  }
}

// ---------- flexibilidade: outras formas de dizer a mesma coisa ----------
var __verbos = {
  abre: 'abrir', abra: 'abrir', cria: 'criar', crie: 'criar', apaga: 'apagar', apague: 'apagar', delete: 'deletar', deleta: 'deletar',
  exclui: 'excluir', exclua: 'excluir', remove: 'remover', remova: 'remover', mostra: 'mostrar', mostre: 'mostrar', veja: 'ver',
  oculta: 'ocultar', oculte: 'ocultar', esconda: 'esconder', desce: 'descer', desca: 'descer', sobe: 'subir', suba: 'subir',
  vai: 'ir', va: 'ir', volta: 'voltar', volte: 'voltar', clica: 'clicar', clique: 'clicar', toca: 'tocar', toque: 'tocar',
  desliza: 'deslizar', deslize: 'deslizar', rola: 'rolar', role: 'rolar', lista: 'listar', liste: 'listar', digita: 'digitar',
  digite: 'digitar', instala: 'instalar', instale: 'instalar', desinstala: 'desinstalar', desinstale: 'desinstalar',
  desliga: 'desligar', desligue: 'desligar', pesquisa: 'pesquisar', pesquise: 'pesquisar', procura: 'procurar', procure: 'procurar',
  le: 'ler', leia: 'ler', edita: 'editar', edite: 'editar', seleciona: 'selecionar', selecione: 'selecionar', entra: 'entrar',
  entre: 'entrar', muda: 'mudar', mude: 'mudar', executa: 'executar', execute: 'executar', fala: 'falar', fale: 'falar',
  copia: 'copiar', copie: 'copiar', cole: 'colar', aumenta: 'aumentar', aumente: 'aumentar', diminui: 'diminuir',
  diminua: 'diminuir', assiste: 'assistir', assista: 'assistir', curte: 'curtir', curta: 'curtir', pausa: 'pausar', pause: 'pausar'
};
function __variantes(texto) {
  var p = String(texto).trim().split(/\s+/), antes;
  // tira pedidos educados do começo e do fim
  do {
    antes = p.length;
    var ini = API.n(p.slice(0, 3).join(' '));
    var m = ini.match(/^(por favor|por gentileza|ei|ok|audix|agora|voce pode|voce consegue|pode|consegue|eu quero|eu queria|quero|queria|gostaria de|me)\b,?/);
    if (m && p.length > m[1].split(' ').length) p = p.slice(m[1].split(' ').length);
  } while (p.length < antes);
  var frase = p.join(' ').replace(/[\s,]+(por favor|por gentileza|pra mim|para mim|agora)[.!?]?$/i, '').replace(/[.!?]+$/, '');
  p = frase.split(' ');
  var verbo = API.n(p[0]);
  if (__verbos.hasOwnProperty(verbo)) p[0] = __verbos[verbo];
  frase = p.join(' ');
  var semArtigos = frase.split(' ').filter(function (w, i) { return i === 0 || !/^(o|a|os|as)$/i.test(w); }).join(' ');
  var sin = [frase, semArtigos].map(function (f) {
    return f.replace(/^(\S+)/, function (w) { var v = API.n(w); v = __verbos[v] || v; return v === 'mostrar' ? 'listar' : v === 'listar' ? 'mostrar' : w; });
  });
  return [String(texto).trim(), frase, semArtigos].concat(sin).filter(function (v, i, l) { return v && l.indexOf(v) === i; });
}

// ---------- idiomas (ver TRADUCAO.md) ----------
// Só o começo (o comando) é traduzido; o resto é o texto da pessoa e fica igual.
var __frases = {
  en: 'help=ajuda;open file=abrir arquivo;open website=abrir site;open=abrir;search youtube for=pesquisar no youtube;search=pesquisar;type=digitar;search files=buscar arquivos;find files=buscar arquivos;search apps=buscar apps;find apps=buscar apps;rename=renomear;install=instalar;update=atualizar;cancel=cancelar;create folder=criar pasta;create file=criar arquivo;delete command=desinstalar comando;delete word=apagar palavra;delete text=apagar texto;delete=deletar;uninstall command=desinstalar comando;uninstall=desinstalar;install command=instalar comando;install apk=instalar apk;read screen=ler tela;read file=ler arquivo;list files=listar arquivos;list apps=listar apps;folder=pasta;edit=editar;select all=selecionar tudo;select=selecionar;tap=clicar;click=clicar;hold=segurar;show labels=mostrar etiquetas;hide labels=ocultar etiquetas;show grid=mostrar grade;hide grid=ocultar grade;scroll down=deslizar para baixo;scroll up=deslizar para cima;swipe left=deslizar para esquerda;swipe right=deslizar para direita;home=inicio;back=voltar;recents=recentes;notifications=notificacoes;quick settings=configuracoes rapidas;lock screen=bloquear tela;screenshot=captura de tela;volume up=aumentar volume;volume down=diminuir volume;stop listening=desligar terminal;next=proximo;previous=anterior;where am i=onde estou;run=executar;turn on bluetooth=ligar bluetooth;turn off bluetooth=desligar bluetooth;connect=conectar;disconnect=desconectar;copy=copiar;paste=colar;cut=recortar',
  es: 'ayuda=ajuda;abrir archivo=abrir arquivo;abrir sitio=abrir site;abre=abrir;buscar en youtube=pesquisar no youtube;buscar=pesquisar;escribir=digitar;escribe=digitar;buscar archivos=buscar arquivos;buscar aplicaciones=buscar apps;renombrar=renomear;crear carpeta=criar pasta;crear archivo=criar arquivo;borrar comando=desinstalar comando;borrar palabra=apagar palavra;borrar texto=apagar texto;borrar=deletar;desinstalar=desinstalar;instalar comando=instalar comando;leer pantalla=ler tela;leer archivo=ler arquivo;listar archivos=listar arquivos;listar apps=listar apps;carpeta=pasta;editar=editar;seleccionar todo=selecionar tudo;seleccionar=selecionar;toca=clicar;pulsa=clicar;mantener=segurar;mostrar etiquetas=mostrar etiquetas;ocultar etiquetas=ocultar etiquetas;mostrar cuadricula=mostrar grade;ocultar cuadricula=ocultar grade;desliza abajo=deslizar para baixo;desliza arriba=deslizar para cima;desliza izquierda=deslizar para esquerda;desliza derecha=deslizar para direita;inicio=inicio;atras=voltar;recientes=recentes;notificaciones=notificacoes;ajustes rapidos=configuracoes rapidas;bloquear pantalla=bloquear tela;captura de pantalla=captura de tela;subir volumen=aumentar volume;bajar volumen=diminuir volume;dejar de escuchar=desligar terminal;siguiente=proximo;anterior=anterior;donde estoy=onde estou;ejecutar=executar;activar bluetooth=ligar bluetooth;desactivar bluetooth=desligar bluetooth;conectar=conectar;desconectar=desconectar;copiar=copiar;pegar=colar;cortar=recortar'
};
var __regras = {
  geral: [
    ['(?:authorize|allow|autorizar|permitir) (?:screen|pantalla) (?:for|para) (.+)', 'autorizar tela para $1'],
    ['(?:authorize|allow|autorizar|permitir) (?:system|sistema) (?:for|para) (.+)', 'autorizar sistema para $1'],
    ['(?:speak results|leer resultados)', 'falar resultados'], ['(?:silent mode|modo silencioso)', 'modo silencioso'],
    ['(?:play|reproducir)(?: the)? (?:music|song|musica|cancion)', 'tocar musica'],
    ['(?:play|reproducir)(?: the)? (?:music|song|musica|cancion) (.+)', 'tocar musica $1'],
    ['(?:pause|pausar)(?: the)? (?:music|song|musica|cancion)', 'pausar musica'],
    ['(?:next song|next track|siguiente cancion)', 'proxima musica'], ['(?:previous song|previous track|cancion anterior)', 'musica anterior'],
    ['(?:app info|informacion de) (.+)', 'informacoes do app $1'], ['(?:priority help|ayuda prioridad)', 'ajuda prioridade'],
    ['(?:root mode|modo root)', 'modo root'], ['(?:exit root|salir de root)', 'sair do root'],
    ['(?:pause|pausar)(?: video)?', 'pausar video'], ['(?:resume|continuar)(?: video)?', 'continuar video'],
    ['(?:next video|siguiente video)', 'proximo video'], ['(?:previous video|video anterior)', 'video anterior'],
    ['(?:skip ad|saltar anuncio)', 'pular anuncio'], ['(?:like video|me gusta)', 'curtir'],
    ['(?:subscribe|suscribirme)', 'inscrever'], ['(?:full ?screen|pantalla completa)', 'tela cheia'],
    ['(?:play video|ver video) (.+)', 'tocar video $1'], ['(?:open channel|abrir canal) (.+)', 'canal $1']
  ],
  editor: [
    ['(?:exit|close|salir|cerrar)', 'sair'], ['(?:save|guardar)', 'salvar'], ['(?:undo|deshacer)', 'desfazer'],
    ['(?:next|siguiente)', 'proximo'], ['(?:previous|anterior)', 'anterior'], ['(?:read|leer)', 'ler'],
    ['(?:read line|leer linea) (.+)', 'ler linha $1'], ['(?:go to line|line|ir a la linea|linea) (.+)', 'linha $1'],
    ['(?:size|tamano) (.+)', 'tamanho $1'],
    ['(?:replace line|sustituir linea) (.+?) (?:with|por) (.+)', 'substituir linha $1 por $2'],
    ['(?:replace|cambiar) (.+?) (?:with|por) (.+)', 'trocar $1 por $2'],
    ['(?:insert after line|insertar despues de la linea) (.+)', 'inserir depois da linha $1'],
    ['(?:delete line|borrar linea) (.+)', 'apagar linha $1'], ['(?:add|write|anadir|escribir) (.+)', 'adicionar $1']
  ]
};
// compara sem acentos, mas devolve os trechos da pessoa como foram ditos
function __aplicar(t, regras) {
  var limpo = API.n(t);
  for (var i = 0; i < regras.length; i++) {
    var m = limpo.match(new RegExp('^' + regras[i][0] + '$'));
    if (!m) continue;
    var fim = 0;
    return regras[i][1].replace(/\$(\d)/g, function (_, k) {
      var ini = limpo.indexOf(m[k], fim);
      fim = ini + m[k].length;
      return limpo.length === t.length ? t.slice(ini, fim) : m[k];
    });
  }
  return null;
}
function __traduzir(texto) {
  var id = __chamar('memoria.ler', ['idioma', '']) || String((globalThis.navigator || {}).language || 'pt').slice(0, 2);
  if (id === 'pt') return texto;
  var t = String(texto).trim(), limpo = API.n(t);
  var regra = __aplicar(t, __regras.geral);
  if (regra !== null) return regra;
  var pares = __frases[id === 'es' ? 'es' : 'en'].split(';').map(function (p) { return p.split('='); })
    .sort(function (a, b) { return b[0].length - a[0].length; });
  for (var i = 0; i < pares.length; i++) {
    var de = pares[i][0];
    if (limpo === de || limpo.indexOf(de + ' ') === 0) return pares[i][1] + t.slice(de.length);
  }
  return t;
}

// Tenta cada comando em ordem; o que devolver false/undefined passa a vez.
// Se ninguém aceitar a frase original, tenta de novo com a frase simplificada.
__exec = function (texto) {
  var saida = null, ok = true;
  try {
    var lista = __cmds.slice(), formas = __variantes(__traduzir(texto));
    for (var v = 0; v < formas.length && saida === null; v++) {
      for (var i = 0; i < lista.length; i++) {
        var r = lista[i].comando(formas[v]);
        if (r === false || r === undefined || r === null) continue;
        saida = r === true ? '' : String(r);
        break;
      }
    }
    if (saida === null) { saida = 'não conheço esse comando (diga ajuda)'; ok = false; }
  } catch (e) {
    ok = false;
    saida = e === __CANCELADO ? 'cancelado' : 'erro: ' + e.message;
  }
  __cmds.forEach(function (c) {
    if (c.aoResultado) try { c.aoResultado(saida, ok); } catch (e) {}
  });
  return JSON.stringify({ saida: __dizer(saida), ok: ok });
};
})();
