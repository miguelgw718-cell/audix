package com.audix;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.File;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;

public class MainActivity extends Activity {
    private LinearLayout tela;
    private ScrollView rolo;
    private SharedPreferences prefs;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("audix", MODE_PRIVATE);
        Motor.instalarPadrao(this, false);
        if (!prefs.getBoolean("iconePedido", false)) { // uma vez: oferece o atalho na tela inicial
            prefs.edit().putBoolean("iconePedido", true).apply();
            fixarIcone();
        }
        if (getIntent().getBooleanExtra("repo", false)) pedir("repositorio", "Repositório (https://... ou http://localhost)");
    }
    @Override protected void onNewIntent(Intent i) {
        if (i.getBooleanExtra("repo", false)) pedir("repositorio", "Repositório (https://... ou http://localhost)");
    }
    @Override protected void onResume() { super.onResume(); montar(); }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { montar(); }

    private boolean temArquivos() {
        try { return (Boolean) Environment.class.getMethod("isExternalStorageManager").invoke(null); }
        catch (Exception antigo) { return checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE") == 0; }
    }
    private boolean temAcessibilidade() {
        String s = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s != null && s.contains(getPackageName() + "/");
    }

    private void montar() {
        tela = new LinearLayout(this);
        tela.setOrientation(LinearLayout.VERTICAL);
        tela.setPadding(40, 60, 40, 60);
        texto("audix", 34, 0xFF22E06B);
        texto("terminal por voz", 16, 0xFFAAAAAA);

        botao(marca(checkSelfPermission("android.permission.RECORD_AUDIO") == 0) + "Microfone e notificações", new Runnable() { public void run() {
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS"}, 1);
        } });
        botao(marca(Settings.canDrawOverlays(this)) + "Aparecer sobre outros apps", new Runnable() { public void run() {
            abrir(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } });
        botao(marca(temArquivos()) + "Acesso aos arquivos", new Runnable() { public void run() {
            if (android.os.Build.VERSION.SDK_INT >= 30)
                abrir(new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", Uri.parse("package:" + getPackageName())));
            else requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 2);
        } });
        botao(marca(temAcessibilidade()) + "Acessibilidade", new Runnable() { public void run() {
            abrir(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } });
        texto("Se a acessibilidade aparecer bloqueada (\"configuração restrita\"): botão abaixo > menu ⋮ > Permitir configurações restritas.", 12, 0xFF888888);
        botao("Informações do app", new Runnable() { public void run() {
            abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } });

        if (android.os.Build.VERSION.SDK_INT >= 31)
            botao(marca(checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == 0) + "Bluetooth (dispositivos próximos)", new Runnable() { public void run() {
                requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"}, 3);
            } });
        botao("Colocar ícone na tela inicial", new Runnable() { public void run() { fixarIcone(); } });
        botao("Falar resultados em voz alta: " + ("1".equals(prefs.getString("falar", "")) ? "LIGADO" : "desligado"), new Runnable() { public void run() {
            prefs.edit().putString("falar", "1".equals(prefs.getString("falar", "")) ? "" : "1").apply();
            montar();
        } });
        botao("▶ LIGAR TERMINAL", new Runnable() { public void run() {
            if (checkSelfPermission("android.permission.RECORD_AUDIO") != 0 || !Settings.canDrawOverlays(MainActivity.this)) {
                new AlertDialog.Builder(MainActivity.this).setMessage("Libere o microfone e \"aparecer sobre outros apps\" primeiro.").setPositiveButton("OK", null).show();
                return;
            }
            startService(new Intent(MainActivity.this, TerminalService.class));
        } });
        botao("■ Fechar terminal", new Runnable() { public void run() { stopService(new Intent(MainActivity.this, TerminalService.class)); } });

        botao("Repositório: " + prefs.getString("repositorio", "(não definido)"), new Runnable() { public void run() {
            pedir("repositorio", "Repositório (https://... ou http://localhost)");
        } });
        botao("Palavra de ativação: " + (prefs.getString("ativacao", "").length() == 0 ? "(nenhuma)" : prefs.getString("ativacao", "")), new Runnable() { public void run() {
            pedir("ativacao", "Só executa frases que começam com (vazio = todas)");
        } });
        botao("Restaurar comandos originais", new Runnable() { public void run() {
            Motor.instalarPadrao(MainActivity.this, true);
            recarregar();
        } });

        final List<String> ids = Motor.ordem(this);
        texto("\nComandos instalados (" + ids.size() + "), na ordem de prioridade:", 16, 0xFFFFFFFF);
        texto("toque no nome: documentação e permissões; ▲ ▼ prioridade; ✕ desinstala", 12, 0xFF888888);
        botao("Restaurar ordem original", new Runnable() { public void run() {
            prefs.edit().remove("ordem").apply();
            recarregar();
        } });
        for (int i = 0; i < ids.size(); i++) linha(ids, i);

        int rolagem = rolo == null ? 0 : rolo.getScrollY();
        rolo = new ScrollView(this);
        rolo.setBackgroundColor(0xFF000000);
        rolo.addView(tela);
        setContentView(rolo);
        final int y = rolagem;
        rolo.post(new Runnable() { public void run() { rolo.scrollTo(0, y); } });
    }

    private void linha(final List<String> ids, final int i) {
        String codigo = Motor.ler(new File(Motor.pasta(this), ids.get(i) + ".audix"));
        final String nome = Motor.nomeDe(codigo) != null ? Motor.nomeDe(codigo) : ids.get(i);
        final String doc = Motor.documentacaoDe(codigo);
        final String id = ids.get(i), fonte = codigo;
        final boolean original = Motor.ehOriginal(this, id);
        LinearLayout l = new LinearLayout(this);
        Button b = new Button(this);
        b.setText((i + 1) + ". " + nome);
        b.setAllCaps(false);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            AlertDialog.Builder d = new AlertDialog.Builder(MainActivity.this).setTitle(nome).setMessage(doc).setPositiveButton("OK", null);
            if (!original) d.setNeutralButton("Permissões", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface x, int w) { permissoes(id, nome, fonte); }
            });
            d.show();
        } });
        l.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        if (!original) {
            Button x = new Button(this);
            x.setText("✕");
            x.setTextColor(0xFFFF6666);
            x.setContentDescription("desinstalar " + nome);
            x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Desinstalar \"" + nome + "\"?").setNegativeButton("Cancelar", null)
                        .setPositiveButton("Desinstalar", new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { Motor.apagarComando(MainActivity.this, id); recarregar(); }
                        }).show();
            } });
            l.addView(x, (int) (52 * getResources().getDisplayMetrics().density), -2);
        }
        for (final int passo : new int[]{-1, 1}) {
            Button s = new Button(this);
            s.setText(passo < 0 ? "▲" : "▼");
            s.setContentDescription((passo < 0 ? "subir " : "descer ") + nome);
            s.setEnabled(i + passo >= 0 && i + passo < ids.size());
            s.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                Collections.swap(ids, i, i + passo);
                prefs.edit().putString("ordem", new JSONArray(ids).toString()).apply();
                recarregar();
            } });
            l.addView(s, (int) (52 * getResources().getDisplayMetrics().density), -2);
        }
        tela.addView(l);
    }

    private void permissoes(final String id, String nome, String codigo) {
        final String[] chaves = {"tela", "sistema"};
        java.util.Set<String> atuais = Motor.permissoes(this, id, codigo);
        new AlertDialog.Builder(this).setTitle("Permissões de " + nome)
                .setMultiChoiceItems(new String[]{"Ler e controlar a tela", "Executar comandos do sistema (e root)"},
                        new boolean[]{atuais.contains("tela"), atuais.contains("sistema")},
                        new DialogInterface.OnMultiChoiceClickListener() {
                            public void onClick(DialogInterface d, int qual, boolean marcado) {
                                Motor.permitir(MainActivity.this, id, chaves[qual], marcado);
                            }
                        })
                .setPositiveButton("Pronto", null)
                .setOnDismissListener(new DialogInterface.OnDismissListener() {
                    public void onDismiss(DialogInterface d) { recarregar(); }
                }).show();
    }

    /** Pede à tela inicial um atalho com o ícone (Android 8+, por reflexão). */
    private void fixarIcone() {
        try {
            Object sm = getSystemService("shortcut");
            Class<?> info = Class.forName("android.content.pm.ShortcutInfo");
            Class<?> builder = Class.forName("android.content.pm.ShortcutInfo$Builder");
            Object b = builder.getConstructor(android.content.Context.class, String.class).newInstance(this, "audix");
            builder.getMethod("setShortLabel", CharSequence.class).invoke(b, "audix");
            builder.getMethod("setIcon", android.graphics.drawable.Icon.class)
                    .invoke(b, android.graphics.drawable.Icon.createWithResource(this, getApplicationInfo().icon));
            builder.getMethod("setIntent", Intent.class).invoke(b, new Intent(this, MainActivity.class).setAction(Intent.ACTION_MAIN));
            Object atalho = builder.getMethod("build").invoke(b);
            Class.forName("android.content.pm.ShortcutManager")
                    .getMethod("requestPinShortcut", info, android.content.IntentSender.class).invoke(sm, atalho, null);
        } catch (Exception e) {
            android.widget.Toast.makeText(this, "Arraste o audix da lista de apps para a tela inicial", android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void recarregar() {
        if (TerminalService.instancia != null) startService(new Intent(this, TerminalService.class).setAction("recarregar"));
        montar();
    }

    private String marca(boolean ok) { return ok ? "✓ " : "○ "; }
    private void abrir(Intent i) {
        try { startActivity(i); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
    }
    private void texto(String s, int tam, int cor) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(tam);
        t.setTextColor(cor);
        tela.addView(t);
    }
    private void botao(String s, final Runnable r) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        tela.addView(b);
    }
    private void pedir(final String chave, String titulo) {
        final EditText e = new EditText(this);
        e.setSingleLine(true);
        e.setText(prefs.getString(chave, ""));
        new AlertDialog.Builder(this).setTitle(titulo).setView(e).setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String v = e.getText().toString().trim();
                        if (chave.equals("repositorio") && v.length() > 0 && !Motor.enderecoPermitido(v)) {
                            android.widget.Toast.makeText(MainActivity.this, "Use https:// (http só em localhost)", android.widget.Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (v.length() == 0) prefs.edit().remove(chave).apply();
                        else prefs.edit().putString(chave, v).apply();
                        montar();
                    }
                }).show();
    }
}
