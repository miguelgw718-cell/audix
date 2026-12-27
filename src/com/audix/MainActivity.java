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
        if (getIntent().getBooleanExtra("repo", false)) pedir("repositorio", Idioma.t(MainActivity.this, "Repositório (https://... ou http://localhost)", "Repository (https://... or http://localhost)", "Repositorio (https://... o http://localhost)"));
    }
    @Override protected void onNewIntent(Intent i) {
        if (i.getBooleanExtra("repo", false)) pedir("repositorio", Idioma.t(MainActivity.this, "Repositório (https://... ou http://localhost)", "Repository (https://... or http://localhost)", "Repositorio (https://... o http://localhost)"));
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
        TextView marca = (TextView) tela.getChildAt(tela.getChildCount() - 1);
        int lado = (int) (40 * getResources().getDisplayMetrics().density);
        android.graphics.drawable.Drawable icone = getApplicationInfo().loadIcon(getPackageManager());
        icone.setBounds(0, 0, lado, lado);
        marca.setCompoundDrawables(icone, null, null, null);
        marca.setCompoundDrawablePadding(lado / 4);
        marca.setGravity(android.view.Gravity.CENTER_VERTICAL);
        texto(Idioma.t(MainActivity.this, "terminal por voz", "voice terminal", "terminal por voz"), 16, 0xFFAAAAAA);

        botao(marca(checkSelfPermission("android.permission.RECORD_AUDIO") == 0) + Idioma.t(MainActivity.this, "Microfone e notificações", "Microphone and notifications", "Micrófono y notificaciones"), new Runnable() { public void run() {
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS"}, 1);
        } });
        botao(marca(Settings.canDrawOverlays(this)) + Idioma.t(MainActivity.this, "Aparecer sobre outros apps", "Display over other apps", "Mostrar sobre otras apps"), new Runnable() { public void run() {
            abrir(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } });
        botao(marca(temArquivos()) + Idioma.t(MainActivity.this, "Acesso aos arquivos", "File access", "Acceso a archivos"), new Runnable() { public void run() {
            if (android.os.Build.VERSION.SDK_INT >= 30)
                abrir(new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", Uri.parse("package:" + getPackageName())));
            else requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 2);
        } });
        botao(marca(temAcessibilidade()) + Idioma.t(MainActivity.this, "Acessibilidade", "Accessibility", "Accesibilidad"), new Runnable() { public void run() {
            abrir(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } });
        texto(Idioma.t(MainActivity.this, "Se a acessibilidade aparecer bloqueada (\"configuração restrita\"): botão abaixo > menu ⋮ > Permitir configurações restritas.", "If accessibility is blocked (\"restricted setting\"): button below > ⋮ menu > Allow restricted settings.", "Si la accesibilidad aparece bloqueada (\"ajuste restringido\"): botón de abajo > menú ⋮ > Permitir ajustes restringidos."), 12, 0xFF888888);
        botao(Idioma.t(MainActivity.this, "Informações do app", "App info", "Información de la app"), new Runnable() { public void run() {
            abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } });

        if (android.os.Build.VERSION.SDK_INT >= 31)
            botao(marca(checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == 0) + Idioma.t(MainActivity.this, "Bluetooth (dispositivos próximos)", "Bluetooth (nearby devices)", "Bluetooth (dispositivos cercanos)"), new Runnable() { public void run() {
                requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"}, 3);
            } });
        botao(Idioma.t(MainActivity.this, "Colocar ícone na tela inicial", "Add icon to home screen", "Añadir icono al inicio"), new Runnable() { public void run() { fixarIcone(); } });
        final String[] ids_ = {"", "pt", "en", "es"}, nomes_ = {"Auto", "Português", "English", "Español"};
        int atual_ = java.util.Arrays.asList(ids_).indexOf(prefs.getString("idioma", ""));
        final int prox_ = (Math.max(atual_, 0) + 1) % 4;
        botao("🌐 " + nomes_[Math.max(atual_, 0)], new Runnable() { public void run() {
            prefs.edit().putString("idioma", ids_[prox_]).apply();
            stopService(new Intent(MainActivity.this, TerminalService.class));
            recreate();
        } });
        botao(Idioma.t(MainActivity.this, "Falar resultados em voz alta: ", "Speak results aloud: ", "Leer resultados en voz alta: ") + ("1".equals(prefs.getString("falar", "")) ? Idioma.t(MainActivity.this, "LIGADO", "ON", "ACTIVADO") : Idioma.t(MainActivity.this, "desligado", "off", "desactivado")), new Runnable() { public void run() {
            prefs.edit().putString("falar", "1".equals(prefs.getString("falar", "")) ? "" : "1").apply();
            montar();
        } });
        botao(Idioma.t(MainActivity.this, "▶ LIGAR TERMINAL", "▶ START TERMINAL", "▶ ENCENDER TERMINAL"), new Runnable() { public void run() {
            if (checkSelfPermission("android.permission.RECORD_AUDIO") != 0 || !Settings.canDrawOverlays(MainActivity.this)) {
                new AlertDialog.Builder(MainActivity.this).setMessage(Idioma.t(MainActivity.this, "Libere o microfone e \"aparecer sobre outros apps\" primeiro.", "Allow the microphone and \"display over other apps\" first.", "Permite primero el micrófono y \"mostrar sobre otras apps\".")).setPositiveButton("OK", null).show();
                return;
            }
            startService(new Intent(MainActivity.this, TerminalService.class));
        } });
        botao(Idioma.t(MainActivity.this, "■ Fechar terminal", "■ Close terminal", "■ Cerrar terminal"), new Runnable() { public void run() { stopService(new Intent(MainActivity.this, TerminalService.class)); } });

        botao(Idioma.t(MainActivity.this, "Repositório: ", "Repository: ", "Repositorio: ") + prefs.getString("repositorio", Idioma.t(MainActivity.this, "(não definido)", "(not set)", "(sin definir)")), new Runnable() { public void run() {
            pedir("repositorio", Idioma.t(MainActivity.this, "Repositório (https://... ou http://localhost)", "Repository (https://... or http://localhost)", "Repositorio (https://... o http://localhost)"));
        } });
        botao(Idioma.t(MainActivity.this, "Palavra de ativação: ", "Wake word: ", "Palabra de activación: ") + (prefs.getString("ativacao", "").length() == 0 ? Idioma.t(MainActivity.this, "(nenhuma)", "(none)", "(ninguna)") : prefs.getString("ativacao", "")), new Runnable() { public void run() {
            pedir("ativacao", Idioma.t(MainActivity.this, "Só executa frases que começam com (vazio = todas)", "Only run phrases that start with (empty = all)", "Solo ejecuta frases que empiezan con (vacío = todas)"));
        } });
        botao(Idioma.t(MainActivity.this, "Restaurar comandos originais", "Restore original commands", "Restaurar comandos originales"), new Runnable() { public void run() {
            Motor.instalarPadrao(MainActivity.this, true);
            recarregar();
        } });

        final List<String> ids = Motor.ordem(this);
        texto(Idioma.t(MainActivity.this, "\nComandos instalados (", "\nInstalled commands (", "\nComandos instalados (") + ids.size() + Idioma.t(MainActivity.this, "), na ordem de prioridade:", "), in priority order:", "), en orden de prioridad:"), 16, 0xFFFFFFFF);
        texto(Idioma.t(MainActivity.this, "toque no nome: documentação e permissões; ▲ ▼ prioridade; ✕ desinstala", "tap a name: documentation and permissions; ▲ ▼ priority; ✕ uninstall", "toca el nombre: documentación y permisos; ▲ ▼ prioridad; ✕ desinstala"), 12, 0xFF888888);
        botao(Idioma.t(MainActivity.this, "Restaurar ordem original", "Restore original order", "Restaurar orden original"), new Runnable() { public void run() {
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
        final String nome = Idioma.trad(this, "nomes", ids.get(i), Motor.nomeDe(codigo) != null ? Motor.nomeDe(codigo) : ids.get(i));
        final String doc = Idioma.trad(this, "docs", ids.get(i), Motor.documentacaoDe(codigo));
        final String id = ids.get(i), fonte = codigo;
        final boolean original = Motor.ehOriginal(this, id);
        LinearLayout l = new LinearLayout(this);
        Button b = new Button(this);
        b.setText((i + 1) + ". " + nome);
        b.setAllCaps(false);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            AlertDialog.Builder d = new AlertDialog.Builder(MainActivity.this).setTitle(nome).setMessage(doc).setPositiveButton("OK", null);
            if (!original) d.setNeutralButton(Idioma.t(MainActivity.this, "Permissões", "Permissions", "Permisos"), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface x, int w) { permissoes(id, nome, fonte); }
            });
            d.show();
        } });
        l.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        if (!original) {
            Button x = new Button(this);
            x.setText("✕");
            x.setTextColor(0xFFFF6666);
            x.setContentDescription(Idioma.t(MainActivity.this, "desinstalar ", "uninstall ", "desinstalar ") + nome);
            x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle("Desinstalar \"" + nome + "\"?").setNegativeButton(Idioma.t(MainActivity.this, "Cancelar", "Cancel", "Cancelar"), null)
                        .setPositiveButton(Idioma.t(MainActivity.this, "Desinstalar", "Uninstall", "Desinstalar"), new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { Motor.apagarComando(MainActivity.this, id); recarregar(); }
                        }).show();
            } });
            l.addView(x, (int) (52 * getResources().getDisplayMetrics().density), -2);
        }
        for (final int passo : new int[]{-1, 1}) {
            Button s = new Button(this);
            s.setText(passo < 0 ? "▲" : "▼");
            s.setContentDescription((passo < 0 ? Idioma.t(MainActivity.this, "subir ", "move up ", "subir ") : Idioma.t(MainActivity.this, "descer ", "move down ", "bajar ")) + nome);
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
        new AlertDialog.Builder(this).setTitle(Idioma.t(MainActivity.this, "Permissões de ", "Permissions for ", "Permisos de ") + nome)
                .setMultiChoiceItems(new String[]{Idioma.t(MainActivity.this, "Ler e controlar a tela", "Read and control the screen", "Leer y controlar la pantalla"), Idioma.t(MainActivity.this, "Executar comandos do sistema (e root)", "Run system commands (and root)", "Ejecutar comandos del sistema (y root)")},
                        new boolean[]{atuais.contains("tela"), atuais.contains("sistema")},
                        new DialogInterface.OnMultiChoiceClickListener() {
                            public void onClick(DialogInterface d, int qual, boolean marcado) {
                                Motor.permitir(MainActivity.this, id, chaves[qual], marcado);
                            }
                        })
                .setPositiveButton(Idioma.t(MainActivity.this, "Pronto", "Done", "Listo"), null)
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
            android.widget.Toast.makeText(this, Idioma.t(MainActivity.this, "Arraste o audix da lista de apps para a tela inicial", "Drag audix from the app list to the home screen", "Arrastra audix de la lista de apps al inicio"), android.widget.Toast.LENGTH_LONG).show();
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
        new AlertDialog.Builder(this).setTitle(titulo).setView(e).setNegativeButton(Idioma.t(MainActivity.this, "Cancelar", "Cancel", "Cancelar"), null)
                .setPositiveButton(Idioma.t(MainActivity.this, "Salvar", "Save", "Guardar"), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String v = e.getText().toString().trim();
                        if (chave.equals("repositorio") && v.length() > 0 && !Motor.enderecoPermitido(v)) {
                            android.widget.Toast.makeText(MainActivity.this, Idioma.t(MainActivity.this, "Use https:// (http só em localhost)", "Use https:// (http only on localhost)", "Usa https:// (http solo en localhost)"), android.widget.Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (v.length() == 0) prefs.edit().remove(chave).apply();
                        else prefs.edit().putString(chave, v).apply();
                        montar();
                    }
                }).show();
    }
}
