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
  return __cmds.map(function (c) { return { id: c.id, nome: c.nome, documentacao: c.documentacao.slice(), interno: c.interno }; });
};

function __chamar(m, args) {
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
  intent: __grupo('intent'),
  memoria: __grupo('memoria'),
  repo: __grupo('repo'),
  web: __grupo('web'),
  bluetooth: __grupo('bluetooth'),
  voz: __grupo('voz'),
  // pede mais um comando de voz; "cancelar" interrompe o comando
  entrada: function (pergunta) {
    var r = __chamar('voz.entrada', [pergunta || '']);
    if (r === null) throw __CANCELADO;
    return r;
  },
  confirmar: function (pergunta) {
    return /^(sim|confirmar|confirmo|pode)\b/.test(API.n(API.entrada(pergunta + ' (diga sim ou não)')));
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
      return { id: c.id, nome: c.nome, descricao: c.descricao, documentacao: c.documentacao, abre: c.abre,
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
  var l = __cmds.filter(function (c) { return API.n(c.nome) === a || API.n(c.id) === a; });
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
  return [String(texto).trim(), frase, semArtigos].filter(function (v, i, l) { return v && l.indexOf(v) === i; });
}

// Tenta cada comando em ordem; o que devolver false/undefined passa a vez.
// Se ninguém aceitar a frase original, tenta de novo com a frase simplificada.
__exec = function (texto) {
  var saida = null, ok = true;
  try {
    var lista = __cmds.slice(), formas = __variantes(texto);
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
  return JSON.stringify({ saida: saida, ok: ok });
};
})();
