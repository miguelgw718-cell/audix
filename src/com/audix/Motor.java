package com.audix;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

/** Motor de comandos: os .audix rodam em um WebView invisível e chamam o Android por uma ponte. */
class Motor {
    private final TerminalService servico;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final SharedPreferences memoria;
    private WebView web;
    private boolean pronto;
    private volatile boolean root;
    static volatile boolean emRoot; // para o "#" da janela
    private final String chave = java.util.UUID.randomUUID().toString();

    Motor(TerminalService s) {
        servico = s;
        memoria = s.getSharedPreferences("audix", Context.MODE_PRIVATE);
        instalarPadrao(s, false);
        web = new WebView(s);
        web.getSettings().setJavaScriptEnabled(true);
        web.addJavascriptInterface(new Ponte(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String url) { pronto = true; v.evaluateJavascript("__iniciar('" + chave + "')", null); }
        });
        web.loadDataWithBaseURL("https://audix.invalid/", "<script>" + asset(s, "motor.js") + "</script>", "text/html", "utf-8", null);
    }

    void fechar() { web.destroy(); }
    /** Relê comandos e ordem. Se um comando estiver rodando, o WebView faz isso quando ele terminar. */
    void recarregar() { if (pronto) web.evaluateJavascript("__carregar()", null); }

    void executar(String texto, final ValueCallback<JSONObject> fim) {
        if (!pronto) { servico.mostrar(Idioma.t(servico, R.string.t_loading)); fim.onReceiveValue(new JSONObject()); return; }
        web.evaluateJavascript("__exec(" + JSONObject.quote(texto) + ")", new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                JSONObject o = new JSONObject();
                try { o = new JSONObject((String) new JSONTokener(v).nextValue()); } catch (Exception ignorado) {}
                fim.onReceiveValue(o);
            }
        });
    }

    // ---------- comandos no disco (pasta privada do app: outros apps não conseguem injetar código) ----------
    static File pasta(Context c) {
        File f = new File(c.getFilesDir(), "comandos");
        f.mkdirs();
        return f;
    }
    static String asset(Context c, String nome) {
        if (nome.startsWith("comandos/")) { // versão traduzida pelo .audixt escolhido
            String s = Idioma.entrada(Idioma.pacote(c, Idioma.atual(c)), nome);
            if (s != null) return s;
        }
        try { return new String(tudo(c.getAssets().open(nome)), "UTF-8"); } catch (IOException e) { return ""; }
    }
    static void instalarPadrao(Context c, boolean forcar) {
        SharedPreferences p = c.getSharedPreferences("audix", Context.MODE_PRIVATE);
        int versao = 1;
        try { versao = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (Exception ignorado) {}
        // numa atualização do app os comandos originais são reescritos; os instalados por você ficam
        if (!forcar && p.getInt("versaoPadrao", 0) >= versao) return;
        new File(pasta(c), "deletar_comando.audix").delete(); // substituído na versão 2
        try {
            for (String n : c.getAssets().list("comandos")) gravar(new File(pasta(c), n), asset(c, "comandos/" + n));
            p.edit().putInt("versaoPadrao", versao).remove("removidos").apply();
        } catch (IOException ignorado) {}
    }

    // ---------- originais e permissões ----------
    static boolean ehOriginal(Context c, String id) {
        try { return Arrays.asList(c.getAssets().list("comandos")).contains(id + ".audix"); }
        catch (IOException e) { return false; }
    }
    /** Original de verdade: mesmo nome de arquivo E mesmo conteúdo que veio no app. */
    static boolean intacto(Context c, String id, String codigo) {
        return ehOriginal(c, id) && asset(c, "comandos/" + id + ".audix").equals(codigo);
    }
    private static String resumo(String s) {
        try {
            return new java.math.BigInteger(1, java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"))).toString(16);
        } catch (Exception e) { throw new RuntimeException(e); }
    }
    /** Permissões valem só para o conteúdo que a pessoa autorizou. */
    static Set<String> permissoes(Context c, String id, String codigo) {
        String[] v = c.getSharedPreferences("permissoes", Context.MODE_PRIVATE).getString(id, "").split("\\|", 2);
        Set<String> r = new HashSet<String>();
        if (v.length == 2 && v[0].equals(resumo(codigo))) for (String p : v[1].split(",")) if (p.length() > 0) r.add(p);
        return r;
    }
    static void permitir(Context c, String id, String permissao, boolean sim) {
        if (!permissao.equals("tela") && !permissao.equals("sistema")) throw new IllegalArgumentException("permissão desconhecida");
        String codigo = ler(new File(pasta(c), id + ".audix"));
        Set<String> r = permissoes(c, id, codigo);
        if (sim) r.add(permissao); else r.remove(permissao);
        c.getSharedPreferences("permissoes", Context.MODE_PRIVATE).edit()
                .putString(id, resumo(codigo) + "|" + android.text.TextUtils.join(",", r)).apply();
    }
    static boolean apagarComando(Context c, String id) {
        if (ehOriginal(c, id)) throw new IllegalArgumentException("comando original não pode ser desinstalado");
        c.getSharedPreferences("permissoes", Context.MODE_PRIVATE).edit().remove(id).apply();
        return new File(pasta(c), id + ".audix").delete();
    }
    static void salvarComando(Context c, String id, String codigo) throws IOException {
        if (ehOriginal(c, id) && !intacto(c, id, codigo))
            throw new IOException("já existe um comando original chamado " + id + ": use outro nome de arquivo");
        gravar(new File(pasta(c), id + ".audix"), codigo);
    }

    /** Lê "var nome" de um .audix sem executar o código. */
    static String nomeDe(String codigo) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\bvar\\s+nome\\s*=\\s*([\"'])(.*?)\\1").matcher(codigo);
        return m.find() ? m.group(2) : null;
    }
    private static double prioridadeDe(String codigo) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\bvar\\s+prioridade\\s*=\\s*(-?\\d+(\\.\\d+)?)").matcher(codigo);
        return m.find() ? Double.parseDouble(m.group(1)) : 50;
    }
    static String ler(File f) {
        try { return new String(tudo(new FileInputStream(f)), "UTF-8"); } catch (IOException e) { return ""; }
    }
    /** Ids na ordem em que são testados (mesma regra do __ordenar em motor.js). */
    static List<String> ordem(Context c) {
        final Map<String, Double> pri = new HashMap<String, Double>();
        for (File f : pasta(c).listFiles())
            if (f.getName().endsWith(".audix")) pri.put(f.getName().replace(".audix", ""), prioridadeDe(ler(f)));
        List<String> base = new ArrayList<String>(pri.keySet());
        Collections.sort(base, new Comparator<String>() {
            public int compare(String a, String b) {
                int r = Double.compare(pri.get(a), pri.get(b));
                return r != 0 ? r : a.compareTo(b);
            }
        });
        List<String> r = new ArrayList<String>();
        try {
            JSONArray salva = new JSONArray(c.getSharedPreferences("audix", Context.MODE_PRIVATE).getString("ordem", ""));
            for (int i = 0; i < salva.length(); i++) if (pri.containsKey(salva.getString(i))) r.add(salva.getString(i));
        } catch (Exception semOrdemSalva) {}
        if (r.isEmpty()) return base;
        for (String id : base) {
            if (r.contains(id)) continue;
            int i = 0;
            while (i < r.size() && pri.get(r.get(i)) <= pri.get(id)) i++;
            r.add(i, id);
        }
        return r;
    }

    static String documentacaoDe(String codigo) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?s)var\\s+documentacao\\s*=\\s*(\\[.*?\\n\\])\\s*;").matcher(codigo);
        if (m.find()) try {
            JSONArray a = new JSONArray(m.group(1));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < a.length(); i++) b.append("• ").append(a.getString(i)).append('\n');
            return b.toString().trim();
        } catch (Exception ignorado) {}
        return "Sem documentação.";
    }

    static String semAcento(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }
    static byte[] tudo(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n, total = 0;
        while ((n = in.read(b)) > 0) {
            total += n;
            if (total > 4_000_000) throw new IOException("grande demais (limite de 4 MB)");
            out.write(b, 0, n);
        }
        in.close();
        return out.toByteArray();
    }
    static void gravar(File f, String s) throws IOException {
        FileOutputStream o = new FileOutputStream(f);
        o.write(s.getBytes("UTF-8"));
        o.close();
    }

    // ---------- shell ----------
    private static String aspas(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    private JSONObject shell(String cmd, boolean comoRoot, String entrada) throws Exception {
        final Process p = new ProcessBuilder(comoRoot ? "su" : "sh", "-c", cmd).redirectErrorStream(true).start();
        final ByteArrayOutputStream saida = new ByteArrayOutputStream();
        Thread leitor = new Thread() {
            public void run() {
                try {
                    byte[] b = new byte[4096];
                    int n;
                    while ((n = p.getInputStream().read(b)) > 0) if (saida.size() < 2_000_000) saida.write(b, 0, n);
                } catch (IOException ignorado) {}
            }
        };
        leitor.start();
        OutputStream o = p.getOutputStream();
        if (entrada != null) o.write(entrada.getBytes("UTF-8"));
        o.close();
        boolean terminou = p.waitFor(30, TimeUnit.SECONDS);
        if (!terminou) p.destroy();
        leitor.join(2000);
        return new JSONObject().put("ok", terminou && p.exitValue() == 0).put("saida", saida.toString("UTF-8").trim());
    }

    // ---------- ponte ----------
    private <T> T naTela(Callable<T> c) throws Exception {
        FutureTask<T> t = new FutureTask<T>(c);
        h.post(t);
        return t.get(10, TimeUnit.SECONDS);
    }
    private AudixService acesso() {
        if (AudixService.instancia == null) throw new IllegalStateException("ative a acessibilidade do audix");
        return AudixService.instancia;
    }

    private class Ponte {
        @JavascriptInterface public String chamar(String segredo, String metodo, String args) {
            if (!chave.equals(segredo)) return "{\"erro\":\"acesso negado\"}";
            try {
                Object r = despachar(metodo, new JSONArray(args));
                return new JSONObject().put("r", r == null ? JSONObject.NULL : r).toString();
            } catch (Exception e) {
                Throwable t = e.getCause() != null ? e.getCause() : e;
                String m = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                return "{\"erro\":" + JSONObject.quote(m) + "}";
            }
        }
    }

    private Object despachar(final String m, final JSONArray a) throws Exception {
        final String s0 = a.optString(0), s1 = a.optString(1);
        // tela e texto
        if (m.startsWith("tela.") || m.equals("texto")) {
            return naTela(new Callable<Object>() {
                public Object call() throws Exception {
                    AudixService x = acesso();
                    if (m.equals("texto")) return x.texto(s0, s1);
                    if (m.equals("tela.global")) return x.global(s0);
                    if (m.equals("tela.etiquetas")) { x.etiquetas(a.getBoolean(0)); return true; }
                    if (m.equals("tela.grade")) { x.grade(a.getBoolean(0)); return true; }
                    if (m.equals("tela.tamanhoGrade")) return x.tamanhoGrade(a.getInt(0));
                    if (m.equals("tela.clicar")) return x.clicar(a.getInt(0), a.optInt(1, 1));
                    if (m.equals("tela.clicarTexto")) return x.clicarTexto(s0, a.optInt(1, 1));
                    if (m.equals("tela.deslizar")) { x.deslizar(s0, a.getDouble(1)); return true; }
                    if (m.equals("tela.ler")) return x.lerTela();
                    if (m.equals("tela.elementos")) return x.elementos();
                    if (m.equals("tela.clicarId")) return x.clicarId(s0);
                    if (m.equals("tela.clicarXY")) { x.tocarXY(a.getInt(0), a.getInt(1), 50); return true; }
                    if (m.equals("tela.segurarXY")) { x.tocarXY(a.getInt(0), a.getInt(1), 800); return true; }
                    if (m.equals("tela.deslizarXY")) { x.arrastar(a.getInt(0), a.getInt(1), a.getInt(2), a.getInt(3), a.optInt(4, 350)); return true; }
                    if (m.equals("tela.tamanho")) return new JSONObject().put("largura", x.tamanho().x).put("altura", x.tamanho().y);
                    if (m.equals("tela.appAtual")) return x.appAtual();
                    if (m.equals("tela.permitirBluetooth")) return x.permitirBluetooth();
                    if (m.equals("tela.botaoInstalar")) return x.botaoInstalar(a.getBoolean(0));
                    if (m.equals("tela.botaoDesinstalar")) return x.botaoDesinstalar(a.getBoolean(0));
                    throw new IllegalArgumentException("função inexistente: " + m);
                }
            });
        }
        if (m.equals("voz.entrada")) return servico.pedirEntrada(s0);
        if (m.equals("voz.falar")) { servico.falar(s0); return true; }
        if (m.equals("voz.mostrar")) { h.post(new Runnable() { public void run() { servico.mostrar(s0); } }); return true; }
        if (m.equals("voz.janela")) { h.post(new Runnable() { public void run() { servico.janela(s0); } }); return true; }
        if (m.equals("voz.desligar")) { h.post(new Runnable() { public void run() { servico.ligar(false); } }); return true; }

        if (m.equals("memoria.ler")) return memoria.getString(s0, a.length() > 1 ? s1 : "");
        if (m.equals("memoria.gravar")) { memoria.edit().putString(s0, s1).apply(); return true; }

        // arquivos
        if (m.equals("arq.raiz") || m.equals("arqsem.raiz")) return Environment.getExternalStorageDirectory().getAbsolutePath();
        if (m.equals("arq.cartaoSD") || m.equals("arqsem.cartaoSD")) return cartaoSD();
        if (m.startsWith("arq.")) return arquivos(m.substring(4), s0, s1, root);
        if (m.startsWith("arqsem.")) return arquivos(m.substring(7), s0, s1, false);

        // sistema
        if (m.equals("sistema.shell")) return shell(s0, root, null);
        if (m.equals("sistema.root")) {
            JSONObject r = shell("id", true, null);
            emRoot = root = r.getBoolean("ok") && r.getString("saida").contains("uid=0");
            return root;
        }
        if (m.equals("sistema.exec")) {
            if (!s0.trim().equals("su")) return shell(s0, root, null);
            JSONObject r = shell("id", true, null); // "su" sozinho: ativa o modo root
            emRoot = root = r.getBoolean("ok") && r.getString("saida").contains("uid=0");
            return r.put("ok", root);
        }
        if (m.equals("sistema.sairRoot")) { emRoot = root = false; return true; }
        if (m.equals("sistema.apps")) {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> l = servico.getPackageManager().queryIntentActivities(i, 0);
            JSONArray r = new JSONArray();
            for (ResolveInfo x : l)
                r.put(new JSONObject().put("nome", x.loadLabel(servico.getPackageManager()).toString())
                        .put("pacote", x.activityInfo.packageName).put("classe", x.activityInfo.name));
            return r;
        }
        if (m.equals("sistema.abrirApp")) {
            iniciar(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(new ComponentName(s0, s1)));
            return true;
        }
        if (m.equals("sistema.abrirCom")) { // caminho, pacote (vazio = o Android escolhe)
            File f = new File(s0);
            protegerApp(f);
            Intent i = new Intent(Intent.ACTION_VIEW).setDataAndType(Provedor.uri(f), Provedor.mime(f.getName()))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (s1.length() > 0) i.setPackage(s1);
            iniciar(i);
            return true;
        }
        if (m.equals("sistema.volume")) {
            AudioManager am = (AudioManager) servico.getSystemService(Context.AUDIO_SERVICE);
            int d = a.getInt(0);
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, d > 0 ? AudioManager.ADJUST_RAISE : d < 0 ? AudioManager.ADJUST_LOWER : AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI);
            return true;
        }
        if (m.equals("sistema.esperar")) { Thread.sleep(Math.max(0, Math.min(5000, a.getInt(0)))); return true; }
        if (m.startsWith("bluetooth.")) return bluetooth(m.substring(10), a.optBoolean(0));
        if (m.equals("sistema.midia")) {
            int tecla = s0.equals("pausar") ? 127 : s0.equals("tocar") ? 126 : s0.equals("proxima") ? 87 : s0.equals("anterior") ? 88 : 85;
            AudioManager am = (AudioManager) servico.getSystemService(Context.AUDIO_SERVICE);
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, tecla));
            am.dispatchMediaKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, tecla));
            return true;
        }
        if (m.equals("sistema.tocando"))
            return ((AudioManager) servico.getSystemService(Context.AUDIO_SERVICE)).isMusicActive();
        if (m.equals("web.baixar")) return baixar(s0, "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120 Safari/537.36");
        // intents: {acao, dados, tipo, pacote, classe, extras:{}}
        if (m.equals("intent.iniciar") || m.equals("intent.transmitir")) {
            JSONObject o = a.getJSONObject(0);
            Intent i = new Intent(o.optString("acao", Intent.ACTION_VIEW));
            String dados = o.optString("dados"), tipo = o.optString("tipo");
            if (dados.length() > 0 && tipo.length() > 0) i.setDataAndType(Uri.parse(dados), tipo);
            else if (dados.length() > 0) i.setData(Uri.parse(dados));
            else if (tipo.length() > 0) i.setType(tipo);
            if (o.has("pacote")) i.setPackage(o.getString("pacote"));
            if (o.has("classe")) i.setClassName(o.getString("pacote"), o.getString("classe"));
            JSONObject e = o.optJSONObject("extras");
            if (e != null) for (Iterator<String> it = e.keys(); it.hasNext(); ) {
                String k = it.next();
                Object v = e.get(k);
                if (v instanceof Boolean) i.putExtra(k, (Boolean) v);
                else if (v instanceof Integer) i.putExtra(k, (Integer) v);
                else if (v instanceof Double) i.putExtra(k, (Double) v);
                else i.putExtra(k, v.toString());
            }
            if (m.equals("intent.iniciar")) iniciar(i); else servico.sendBroadcast(i);
            return true;
        }
        // comandos instalados e repositório
        if (m.equals("cmd.traducao")) return Motor.asset(servico, "traducao.json");
        if (m.equals("cmd.fontes")) {
            JSONArray r = new JSONArray();
            File[] l = pasta(servico).listFiles();
            Arrays.sort(l);
            for (File f : l) {
                if (!f.getName().endsWith(".audix")) continue;
                String id = f.getName().replace(".audix", ""), codigo = ler(f);
                r.put(new JSONObject().put("id", id).put("codigo", codigo).put("interno", intacto(servico, id, codigo))
                        .put("permissoes", new JSONArray(permissoes(servico, id, codigo))));
            }
            return r;
        }
        if (m.equals("cmd.salvar") || m.equals("cmd.apagar") || m.equals("cmd.permitir")) {
            if (!s0.matches("[\\p{L}\\p{N} _-]+")) throw new IllegalArgumentException("nome de comando inválido");
            if (m.equals("cmd.apagar")) return apagarComando(servico, s0);
            if (m.equals("cmd.permitir")) permitir(servico, s0, s1, a.getBoolean(2));
            else salvarComando(servico, s0, s1);
            return true;
        }
        if (m.equals("repo.url")) return memoria.getString("repositorio", "");
        if (m.equals("repo.baixar")) {
            return baixar(s0, null);
        }
        throw new IllegalArgumentException("função inexistente: " + m);
    }

    @SuppressWarnings("deprecation")
    private Object bluetooth(String op, boolean ligar) throws Exception {
        android.bluetooth.BluetoothAdapter b = android.bluetooth.BluetoothAdapter.getDefaultAdapter();
        if (b == null) throw new IOException("este aparelho não tem Bluetooth");
        if (android.os.Build.VERSION.SDK_INT >= 31 && servico.checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != 0)
            throw new IOException("libere o Bluetooth no app audix");
        if (op.equals("estado")) return b.isEnabled();
        if (op.equals("ligar")) { // o próprio Android pede a confirmação
            iniciar(new Intent(ligar ? android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE : "android.bluetooth.adapter.action.REQUEST_DISABLE"));
            return true;
        }
        if (op.equals("pareados")) {
            JSONArray r = new JSONArray();
            for (android.bluetooth.BluetoothDevice d : b.getBondedDevices()) {
                JSONObject o = new JSONObject().put("nome", d.getName() == null ? d.getAddress() : d.getName());
                try { o.put("conectado", (Boolean) d.getClass().getMethod("isConnected").invoke(d)); }
                catch (Exception indisponivel) {}
                r.put(o);
            }
            return r;
        }
        throw new IllegalArgumentException("função inexistente: bluetooth." + op);
    }

    /** https em qualquer lugar; http somente no próprio aparelho (localhost). */
    static boolean enderecoPermitido(String url) {
        try {
            URL u = new URL(url);
            String h = u.getHost().toLowerCase();
            if (u.getProtocol().equals("https")) return h.length() > 0;
            return u.getProtocol().equals("http") && (h.equals("localhost") || h.equals("127.0.0.1") || h.equals("[::1]"));
        } catch (java.net.MalformedURLException e) { return false; }
    }

    private String baixar(String url, String agente) throws IOException {
        if (!enderecoPermitido(url)) throw new IOException("use https (http só em localhost)");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(15000);
        if (agente != null) c.setRequestProperty("User-Agent", agente);
        if (c.getResponseCode() != 200) return null;
        return new String(tudo(c.getInputStream()), "UTF-8");
    }

    private void iniciar(Intent i) throws Exception {
        final Intent x = i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        naTela(new Callable<Object>() {
            public Object call() {
                // o serviço de acessibilidade pode abrir telas mesmo com o app em segundo plano
                Context c = AudixService.instancia != null ? AudixService.instancia : servico;
                c.startActivity(x);
                return null;
            }
        });
    }

    /** A pasta privada do audix (comandos e permissões) não é acessível pela API de arquivos. */
    private void protegerApp(File f) throws IOException {
        String c = f.getCanonicalPath() + "/";
        String dados = servico.getApplicationInfo().dataDir;
        if (c.startsWith(new File(dados).getCanonicalPath() + "/") || c.contains("/com.audix/shared_prefs/") || c.contains("/com.audix/files/"))
            throw new IOException("a pasta privada do audix é protegida");
    }

    static List<String> pastasDaRaiz(int sdk) {
        List<String> r = new ArrayList<String>(Arrays.asList("dev", "proc", "sys", "system"));
        if (sdk >= 26) r.add("vendor");     // Android 8.0
        if (sdk >= 29) r.add("product");    // Android 10
        if (sdk >= 30) r.add("system_ext"); // Android 11
        if (sdk >= 29) r.add("apex");
        r.add("data");
        r.add("etc");
        return r;
    }

    /** Raiz do cartão SD (ex.: /storage/1A2B-3C4D), ou vazio se não houver. */
    private String cartaoSD() {
        for (File f : servico.getExternalFilesDirs(null)) {
            if (f == null || !Environment.isExternalStorageRemovable(f)) continue;
            int p = f.getAbsolutePath().indexOf("/Android/");
            if (p > 0) return f.getAbsolutePath().substring(0, p);
        }
        return "";
    }

    /** Operações de arquivo. Se o acesso normal falhar e o root estiver ativo, usa su. */
    private Object arquivos(String op, String caminho, String extra, boolean root) throws Exception {
        File f = new File(caminho);
        protegerApp(f);
        if (op.equals("ehPasta")) return f.isDirectory() || (root && shell("test -d " + aspas(caminho), true, null).getBoolean("ok"));
        if (op.equals("existe")) return f.exists() || (root && shell("test -e " + aspas(caminho), true, null).getBoolean("ok"));
        if (op.equals("listar")) {
            JSONArray r = new JSONArray();
            File[] l = f.listFiles();
            boolean raiz = f.getCanonicalPath().equals("/");
            if (l != null && !(raiz && l.length == 0)) {
                Arrays.sort(l);
                for (File x : l) r.put(new JSONObject().put("nome", x.getName()).put("pasta", x.isDirectory()).put("data", x.lastModified()).put("tamanho", x.length()));
                return r;
            }
            if (root) {
                JSONObject o = shell("ls -1Ap " + aspas(caminho), true, null);
                if (o.getBoolean("ok")) {
                    for (String n : o.getString("saida").split("\n"))
                        if (n.length() > 0) r.put(new JSONObject().put("nome", n.replace("/", "")).put("pasta", n.endsWith("/")));
                    return r;
                }
            }
            if (raiz) { // o Android não deixa listar /: mostra as pastas que se sabe que existem
                for (String n : pastasDaRaiz(android.os.Build.VERSION.SDK_INT)) r.put(new JSONObject().put("nome", n).put("pasta", true));
                return r;
            }
            throw new IOException("sem acesso a esta pasta");
        }
        if (op.equals("ler")) {
            if (f.canRead()) return new String(tudo(new FileInputStream(f)), "UTF-8");
            if (root) {
                JSONObject o = shell("cat " + aspas(caminho), true, null);
                if (o.getBoolean("ok")) return o.getString("saida");
            }
            throw new IOException("não consegui ler o arquivo");
        }
        if (op.equals("escrever")) {
            try { gravar(f, extra); }
            catch (IOException e) {
                if (!root || !shell("cat > " + aspas(caminho), true, extra).getBoolean("ok")) throw e;
            }
            return true;
        }
        if (op.equals("criarPasta")) return f.mkdir() || (root && shell("mkdir " + aspas(caminho), true, null).getBoolean("ok"));
        if (op.equals("criarArquivo")) {
            try { if (f.createNewFile()) return true; if (f.exists()) return false; } catch (IOException ignorado) {}
            return root && shell("touch " + aspas(caminho), true, null).getBoolean("ok");
        }
        if (op.equals("renomear")) {
            String c = f.getCanonicalPath();
            if (c.equals("/") || c.equals(Environment.getExternalStorageDirectory().getCanonicalPath()))
                throw new IOException("não renomeio a pasta raiz");
            if (extra.length() == 0 || extra.contains("/") || extra.equals(".") || extra.equals("..")) throw new IOException("nome inválido");
            File d = new File(f.getParentFile(), extra);
            protegerApp(d);
            if (d.exists()) throw new IOException("já existe um item com esse nome");
            return f.renameTo(d) || (root && shell("mv -n " + aspas(caminho) + " " + aspas(d.getPath()), true, null).getBoolean("ok"));
        }
        if (op.equals("apagar")) {
            String c = f.getCanonicalPath();
            if (c.equals("/") || c.equals(Environment.getExternalStorageDirectory().getCanonicalPath()))
                throw new IOException("não apago a pasta raiz");
            return apagar(f) || (root && shell("rm -rf " + aspas(caminho), true, null).getBoolean("ok"));
        }
        throw new IllegalArgumentException("função inexistente: arq." + op);
    }

    private static boolean apagar(File f) throws IOException {
        if (!java.nio.file.Files.isSymbolicLink(f.toPath()) && f.isDirectory()) {
            File[] l = f.listFiles();
            if (l != null) for (File x : l) apagar(x);
        }
        return f.delete();
    }
}
