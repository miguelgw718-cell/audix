package com.audix;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.ArrayList;
import java.util.List;

/** Tudo o que mexe na tela: toques, gestos, texto, etiquetas e grade. Chamar sempre na thread principal. */
public class AudixService extends AccessibilityService {
    static AudixService instancia;
    private final Handler h = new Handler(Looper.getMainLooper());
    private Camada camada;
    private boolean etiquetas, grade;
    private int colunas = 4;
    private final List<Rect> alvos = new ArrayList<Rect>();

    @Override protected void onServiceConnected() { instancia = this; }
    @Override public void onDestroy() { instancia = null; super.onDestroy(); }
    @Override public void onInterrupt() {}
    @Override public void onAccessibilityEvent(AccessibilityEvent e) { if (etiquetas) atualizarDepois(600); }

    private final Runnable atualizar = new Runnable() { public void run() { desenhar(); } };
    private void atualizarDepois(long ms) { h.removeCallbacks(atualizar); h.postDelayed(atualizar, ms); }

    Point tamanho() {
        Point p = new Point();
        ((WindowManager) getSystemService(Context.WINDOW_SERVICE)).getDefaultDisplay().getRealSize(p);
        return p;
    }

    // ---------- etiquetas e grade ----------
    void etiquetas(boolean v) { etiquetas = v; if (v) grade = false; desenhar(); }
    void grade(boolean v) { grade = v; if (v) etiquetas = false; desenhar(); }
    int tamanhoGrade(int delta) { colunas = Math.max(2, Math.min(12, colunas + delta)); grade(true); return colunas; }

    private void desenhar() {
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        alvos.clear();
        if (!etiquetas && !grade) {
            if (camada != null) { wm.removeView(camada); camada = null; }
            return;
        }
        if (etiquetas) coletar(getRootInActiveWindow());
        else {
            Point t = tamanho();
            float lado = t.x / (float) colunas;
            int linhas = Math.max(1, Math.round(t.y / lado));
            for (int l = 0; l < linhas; l++)
                for (int c = 0; c < colunas; c++)
                    alvos.add(new Rect((int) (c * lado), l * t.y / linhas, (int) ((c + 1) * lado), (l + 1) * t.y / linhas));
        }
        if (camada == null) {
            camada = new Camada(this);
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            wm.addView(camada, p);
        }
        camada.invalidate();
    }

    private void coletar(AccessibilityNodeInfo n) {
        if (n == null || alvos.size() >= 99) return;
        if (n.isVisibleToUser() && (n.isClickable() || n.isLongClickable() || n.isEditable() || n.isCheckable())) {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            if (r.width() > 0 && r.height() > 0 && !alvos.contains(r)) alvos.add(r);
        }
        for (int i = 0; i < n.getChildCount(); i++) coletar(n.getChild(i));
    }

    private class Camada extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Camada(Context c) { super(c); }
        @Override protected void onDraw(Canvas c) {
            int[] o = new int[2];
            getLocationOnScreen(o);
            float d = getResources().getDisplayMetrics().density;
            p.setTextSize(13 * d);
            for (int i = 0; i < alvos.size(); i++) {
                Rect r = new Rect(alvos.get(i));
                r.offset(-o[0], -o[1]);
                String s = String.valueOf(i + 1);
                if (grade) {
                    p.setStyle(Paint.Style.STROKE); p.setColor(0x9922E06B); p.setStrokeWidth(d);
                    c.drawRect(r, p);
                }
                float x = grade ? r.centerX() - p.measureText(s) / 2 : r.left;
                float y = grade ? r.centerY() : Math.max(r.top, 0);
                p.setStyle(Paint.Style.FILL); p.setColor(0xDD000000);
                c.drawRect(x - 2 * d, y, x + p.measureText(s) + 2 * d, y + 16 * d, p);
                p.setColor(0xFF22E06B);
                c.drawText(s, x, y + 13 * d, p);
            }
        }
    }

    // ---------- toques e gestos (dispatchGesture via reflexão: compilado contra API 23) ----------
    private boolean gesto(float x1, float y1, float x2, float y2, long duracao) {
        try {
            Path path = new Path();
            path.moveTo(x1, y1);
            if (x1 != x2 || y1 != y2) path.lineTo(x2, y2);
            Class<?> traco = Class.forName("android.accessibilityservice.GestureDescription$StrokeDescription");
            Object s = traco.getConstructor(Path.class, long.class, long.class).newInstance(path, 0L, duracao);
            Class<?> builder = Class.forName("android.accessibilityservice.GestureDescription$Builder");
            Object b = builder.newInstance();
            builder.getMethod("addStroke", traco).invoke(b, s);
            Object g = builder.getMethod("build").invoke(b);
            Class<?> desc = Class.forName("android.accessibilityservice.GestureDescription");
            Class<?> cb = Class.forName("android.accessibilityservice.AccessibilityService$GestureResultCallback");
            return (Boolean) AccessibilityService.class.getMethod("dispatchGesture", desc, cb, Handler.class).invoke(this, g, null, null);
        } catch (Exception e) {
            return false;
        }
    }

    /** Esconde a janela do audix enquanto o gesto acontece, para ela não receber o toque. */
    private void gestoLivre(final float x1, final float y1, final float x2, final float y2, final long dur, final int vezes) {
        if (TerminalService.instancia != null) TerminalService.instancia.piscarJanela(350 + vezes * (dur + 120));
        for (int i = 0; i < vezes; i++)
            h.postDelayed(new Runnable() { public void run() { gesto(x1, y1, x2, y2, dur); } }, 150 + i * (dur + 120));
    }

    /** tipo: 1 = toque, 2 = toque duplo, 3 = segurar. */
    boolean clicar(int n, int tipo) {
        if (n < 1 || n > alvos.size()) return false;
        Rect r = alvos.get(n - 1);
        gestoLivre(r.centerX(), r.centerY(), r.centerX(), r.centerY(), tipo == 3 ? 800 : 50, tipo == 2 ? 2 : 1);
        if (grade) grade(false); else if (etiquetas) atualizarDepois(1200);
        return true;
    }

    /** Procura em todas as janelas (menos a do audix): texto igual, palavra inteira e depois parte do texto. */
    boolean clicarTexto(String alvo, int tipo) {
        List<AccessibilityNodeInfo> raizes = new ArrayList<AccessibilityNodeInfo>();
        for (android.view.accessibility.AccessibilityWindowInfo w : getWindows()) {
            AccessibilityNodeInfo n = w.getRoot();
            if (n != null && !getPackageName().contentEquals(String.valueOf(n.getPackageName()))) raizes.add(n);
        }
        AccessibilityNodeInfo ativa = getRootInActiveWindow();
        if (ativa != null) raizes.add(0, ativa);
        Rect r = null;
        for (int modo = 0; modo < 3 && r == null; modo++)
            for (int i = 0; i < raizes.size() && r == null; i++) r = procurar(raizes.get(i), Motor.semAcento(alvo), modo);
        if (r == null) return false;
        gestoLivre(r.centerX(), r.centerY(), r.centerX(), r.centerY(), tipo == 3 ? 800 : 50, tipo == 2 ? 2 : 1);
        if (etiquetas) atualizarDepois(1200);
        return true;
    }

    private Rect procurar(AccessibilityNodeInfo n, String alvo, int modo) {
        if (n == null) return null;
        if (n.isVisibleToUser()) {
            for (CharSequence s : new CharSequence[]{n.getText(), n.getContentDescription()}) {
                if (s == null) continue;
                String t = Motor.semAcento(s.toString()).trim();
                boolean achou = modo == 0 ? t.equals(alvo) : modo == 1
                        ? (" " + t.replaceAll("[^\\p{L}\\p{N}]+", " ") + " ").contains(" " + alvo + " ") : t.contains(alvo);
                if (achou) {
                    Rect r = new Rect();
                    n.getBoundsInScreen(r);
                    if (r.width() > 0 && r.height() > 0) return r;
                }
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) {
            Rect r = procurar(n.getChild(i), alvo, modo);
            if (r != null) return r;
        }
        return null;
    }

    void deslizar(String direcao, double forca) {
        Point t = tamanho();
        float cx = t.x / 2f, cy = t.y / 2f;
        float dx = 0, dy = 0;
        float f = (float) Math.min(0.8, Math.max(0.1, forca));
        if (direcao.equals("cima")) dy = -t.y * f;
        else if (direcao.equals("baixo")) dy = t.y * f;
        else if (direcao.equals("esquerda")) dx = -t.x * f;
        else dx = t.x * f;
        gestoLivre(cx - dx / 2, cy - dy / 2, cx + dx / 2, cy + dy / 2, 350, 1);
    }

    boolean global(String nome) {
        String[] nomes = {"voltar", "inicio", "recentes", "notificacoes", "rapidas", "energia", "dividir", "bloquear", "captura"};
        for (int i = 0; i < nomes.length; i++) if (nomes[i].equals(nome)) return performGlobalAction(i + 1);
        return false;
    }

    String lerTela() {
        StringBuilder b = new StringBuilder();
        ler(getRootInActiveWindow(), b);
        return b.toString().trim();
    }
    private void ler(AccessibilityNodeInfo n, StringBuilder b) {
        if (n == null || b.length() > 3000) return;
        if (n.isVisibleToUser() && !n.isPassword()) {
            CharSequence s = n.getText() != null ? n.getText() : n.getContentDescription();
            if (s != null && s.length() > 0) b.append(s).append(". ");
        }
        for (int i = 0; i < n.getChildCount(); i++) ler(n.getChild(i), b);
    }

    // ---------- API de tela para os comandos ----------
    org.json.JSONArray elementos() throws org.json.JSONException {
        org.json.JSONArray l = new org.json.JSONArray();
        juntar(getRootInActiveWindow(), l);
        return l;
    }
    private void juntar(AccessibilityNodeInfo n, org.json.JSONArray l) throws org.json.JSONException {
        if (n == null || l.length() >= 300) return;
        if (n.isVisibleToUser()) {
            CharSequence s = n.isPassword() ? null : n.getText() != null ? n.getText() : n.getContentDescription();
            boolean age = n.isClickable() || n.isEditable() || n.isCheckable() || n.isScrollable();
            if (s != null || age) {
                Rect r = new Rect();
                n.getBoundsInScreen(r);
                l.put(new org.json.JSONObject().put("texto", s == null ? "" : s.toString())
                        .put("id", n.getViewIdResourceName() == null ? "" : n.getViewIdResourceName())
                        .put("classe", String.valueOf(n.getClassName())).put("clicavel", n.isClickable())
                        .put("editavel", n.isEditable()).put("marcado", n.isChecked()).put("rolavel", n.isScrollable())
                        .put("x", r.centerX()).put("y", r.centerY()).put("largura", r.width()).put("altura", r.height()));
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) juntar(n.getChild(i), l);
    }
    boolean clicarId(String id) {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r == null) return false;
        for (AccessibilityNodeInfo n : r.findAccessibilityNodeInfosByViewId(id))
            for (AccessibilityNodeInfo x = n; x != null; x = x.getParent())
                if (x.isClickable()) return x.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        return false;
    }
    void tocarXY(int x, int y, long duracao) { gestoLivre(x, y, x, y, duracao, 1); }
    void arrastar(int x1, int y1, int x2, int y2, int duracao) { gestoLivre(x1, y1, x2, y2, Math.max(50, Math.min(5000, duracao)), 1); }

    /** Toca no botão de permitir do pop-up de Bluetooth. Só age se for um diálogo do sistema que fala em Bluetooth. */
    boolean permitirBluetooth() {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r == null || r.getPackageName() == null) return false;
        String p = r.getPackageName().toString();
        if (!(p.equals("android") || p.contains("settings") || p.contains("permissioncontroller") || p.contains("systemui") || p.contains("bluetooth"))) return false;
        if (!Motor.semAcento(lerTela()).contains("bluetooth")) return false;
        List<AccessibilityNodeInfo> l = r.findAccessibilityNodeInfosByViewId("android:id/button1");
        if (l != null && !l.isEmpty()) return l.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
        for (String s : new String[]{"permitir", "ativar", "ligar", "desativar", "desligar", "allow"}) {
            AccessibilityNodeInfo n = botao(r, s);
            if (n != null) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        return false;
    }

    String appAtual() {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r == null || r.getPackageName() == null) return "";
        String p = r.getPackageName().toString();
        try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(p, 0)).toString(); }
        catch (Exception e) { return p; }
    }

    /** Clica nos botões do pop-up de desinstalação. Só age se a janela ativa for o instalador do Android. */
    boolean botaoDesinstalar(boolean confirmar) {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r == null || r.getPackageName() == null || !r.getPackageName().toString().contains("packageinstaller")) return false;
        List<AccessibilityNodeInfo> l = r.findAccessibilityNodeInfosByViewId(confirmar ? "android:id/button1" : "android:id/button2");
        if (l != null && !l.isEmpty()) return l.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
        for (String s : confirmar ? new String[]{"desinstalar", "ok", "uninstall"} : new String[]{"cancelar", "cancel"}) {
            AccessibilityNodeInfo n = botao(r, s);
            if (n != null) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        return false;
    }
    /** Botões do pop-up de instalação. Só age se a janela ativa for o instalador do Android. */
    boolean botaoInstalar(boolean confirmar) {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        if (r == null || r.getPackageName() == null || !r.getPackageName().toString().contains("packageinstaller")) return false;
        for (String s : confirmar ? new String[]{"instalar", "atualizar", "install", "update", "actualizar"} : new String[]{"cancelar", "cancel"}) {
            AccessibilityNodeInfo n = botao(r, s);
            if (n != null) return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        if (confirmar) return false;
        List<AccessibilityNodeInfo> l = r.findAccessibilityNodeInfosByViewId("android:id/button2");
        return l != null && !l.isEmpty() && l.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
    private AccessibilityNodeInfo botao(AccessibilityNodeInfo n, String texto) {
        if (n == null) return null;
        if (n.isClickable() && n.getText() != null && Motor.semAcento(n.getText().toString().trim()).equals(texto)) return n;
        for (int i = 0; i < n.getChildCount(); i++) {
            AccessibilityNodeInfo x = botao(n.getChild(i), texto);
            if (x != null) return x;
        }
        return null;
    }

    // ---------- texto ----------
    private AccessibilityNodeInfo campo() {
        AccessibilityNodeInfo r = getRootInActiveWindow();
        return r == null ? null : r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
    }
    private String conteudo(AccessibilityNodeInfo n) {
        try {
            if ((Boolean) n.getClass().getMethod("isShowingHintText").invoke(n)) return "";
        } catch (Exception ignorado) {}
        String s = n.getText() == null ? "" : n.getText().toString();
        try {
            Object dica = n.getClass().getMethod("getHintText").invoke(n);
            if (dica != null && s.equals(dica.toString())) return "";
        } catch (Exception ignorado) {}
        // alguns apps (ex.: mensageiros) mostram a dica como se fosse texto, sem cursor
        if (n.getTextSelectionStart() <= 0 && n.getTextSelectionEnd() <= 0 && (s.equals(String.valueOf(n.getContentDescription()))
                || s.matches("(?i)(mensagem|message|mensaje|digite uma mensagem|type a message|pesquisar|search|buscar)(\u2026|\\.\\.\\.)?"))) return "";
        return s;
    }
    private boolean definir(AccessibilityNodeInfo n, String s, int cursor) {
        Bundle a = new Bundle();
        a.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, s);
        boolean ok = n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, a);
        if (ok) selecao(n, cursor, cursor);
        return ok;
    }
    private boolean selecao(AccessibilityNodeInfo n, int i, int f) {
        Bundle a = new Bundle();
        a.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, i);
        a.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, f);
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, a);
    }

    /** operacao: digitar, apagarTudo, apagarPalavra, apagarSelecao, selecionar, tudo, copiar, colar, recortar, enter, ler */
    Object texto(String op, String arg) {
        AccessibilityNodeInfo n = campo();
        if (n == null) return "toque em um campo de texto primeiro";
        String s = conteudo(n);
        int i = n.getTextSelectionStart(), f = n.getTextSelectionEnd();
        if (i < 0 || f < 0 || i > s.length() || f > s.length()) i = f = s.length();
        if (i > f) { int x = i; i = f; f = x; }
        boolean ok;
        if (op.equals("ler")) return n.isPassword() ? "campo de senha: não leio" : (s.length() == 0 ? "campo vazio" : s);
        else if (op.equals("digitar")) ok = definir(n, s.substring(0, i) + arg + s.substring(f), i + arg.length());
        else if (op.equals("apagarTudo")) ok = definir(n, "", 0);
        else if (op.equals("apagarCaractere")) {
            int de = i == f && i > 0 ? s.offsetByCodePoints(i, -1) : i;
            ok = definir(n, s.substring(0, de) + s.substring(f), de);
        } else if (op.equals("apagarPalavra")) {
            String antes = s.substring(0, i).replaceFirst("\\s*\\S+\\s*$", "");
            ok = definir(n, antes + s.substring(f), antes.length());
        } else if (op.equals("apagarSelecao")) {
            if (i == f) return "nada selecionado";
            ok = definir(n, s.substring(0, i) + s.substring(f), i);
        } else if (op.equals("selecionar")) {
            int p = Motor.semAcento(s).indexOf(Motor.semAcento(arg));
            if (p < 0) return "não encontrei esse texto no campo";
            ok = selecao(n, p, p + arg.length());
        } else if (op.equals("tudo")) ok = selecao(n, 0, s.length());
        else if (op.equals("copiar")) ok = n.performAction(AccessibilityNodeInfo.ACTION_COPY);
        else if (op.equals("colar")) ok = n.performAction(AccessibilityNodeInfo.ACTION_PASTE);
        else if (op.equals("recortar")) ok = n.performAction(AccessibilityNodeInfo.ACTION_CUT);
        else if (op.equals("enter")) ok = n.performAction(0x01020054);
        else return "operação desconhecida";
        return ok ? "feito" : "o campo não aceitou";
    }
}
