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
        if (getIntent().getBooleanExtra("repo", false)) pedir("repositorio", Idioma.t(MainActivity.this, R.string.t_repository_https_or_http_localho));
    }
    @Override protected void onNewIntent(Intent i) {
        if (i.getBooleanExtra("repo", false)) pedir("repositorio", Idioma.t(MainActivity.this, R.string.t_repository_https_or_http_localho));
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
        texto(Idioma.t(MainActivity.this, R.string.t_voice_terminal), 16, 0xFFAAAAAA);

        botao(marca(checkSelfPermission("android.permission.RECORD_AUDIO") == 0) + Idioma.t(MainActivity.this, R.string.t_microphone_and_notifications), new Runnable() { public void run() {
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO", "android.permission.POST_NOTIFICATIONS"}, 1);
        } });
        botao(marca(Settings.canDrawOverlays(this)) + Idioma.t(MainActivity.this, R.string.t_display_over_other_apps), new Runnable() { public void run() {
            abrir(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        } });
        botao(marca(temArquivos()) + Idioma.t(MainActivity.this, R.string.t_file_access), new Runnable() { public void run() {
            if (android.os.Build.VERSION.SDK_INT >= 30)
                abrir(new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION", Uri.parse("package:" + getPackageName())));
            else requestPermissions(new String[]{"android.permission.WRITE_EXTERNAL_STORAGE"}, 2);
        } });
        botao(marca(temAcessibilidade()) + Idioma.t(MainActivity.this, R.string.t_accessibility), new Runnable() { public void run() {
            abrir(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } });
        texto(Idioma.t(MainActivity.this, R.string.t_if_accessibility_is_blocked_rest), 12, 0xFF888888);
        botao(Idioma.t(MainActivity.this, R.string.t_app_info), new Runnable() { public void run() {
            abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } });

        if (android.os.Build.VERSION.SDK_INT >= 31)
            botao(marca(checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == 0) + Idioma.t(MainActivity.this, R.string.t_bluetooth_nearby_devices), new Runnable() { public void run() {
                requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT"}, 3);
            } });
        botao(Idioma.t(MainActivity.this, R.string.t_add_icon_to_home_screen), new Runnable() { public void run() { fixarIcone(); } });
        final java.util.ArrayList<String> ids_ = new java.util.ArrayList<String>(java.util.Arrays.asList("", "pt", "en", "es"));
        final java.util.ArrayList<String> nomes_ = new java.util.ArrayList<String>(java.util.Arrays.asList("Auto", "Português", "English", "Español"));
        for (java.io.File p : Plugins.pasta(this, "xt").listFiles()) {
            String id = p.getName().replace(".audixt", "");
            if (ids_.contains(id)) continue;
            ids_.add(id);
            nomes_.add(Idioma.manifesto(p).optString("nome", id));
        }
        botao("🌐 " + nomes_.get(Math.max(ids_.indexOf(prefs.getString("idioma", "")), 0)), new Runnable() { public void run() {
            new AlertDialog.Builder(MainActivity.this).setItems(nomes_.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int i) {
                    prefs.edit().putString("idioma", ids_.get(i)).apply();
                    Motor.instalarPadrao(MainActivity.this, true);
                    stopService(new Intent(MainActivity.this, TerminalService.class));
                    recreate();
                }
            }).show();
        } });
        botao(Idioma.t(MainActivity.this, R.string.t_speak_results_aloud) + ("1".equals(prefs.getString("falar", "")) ? Idioma.t(MainActivity.this, R.string.t_on) : Idioma.t(MainActivity.this, R.string.t_off)), new Runnable() { public void run() {
            prefs.edit().putString("falar", "1".equals(prefs.getString("falar", "")) ? "" : "1").apply();
            montar();
        } });
        seletor("sc", Idioma.t(this, R.string.t_speech_recognition), "Google");
        seletor("sg", Idioma.t(this, R.string.t_speech_generator), "Android TTS");
        texto(Idioma.t(this, R.string.t_without_a_audix_sc_you_must_inst), 14, 0xFFAAAAAA);
        botao(Idioma.t(MainActivity.this, R.string.t_start_terminal), new Runnable() { public void run() {
            if (checkSelfPermission("android.permission.RECORD_AUDIO") != 0 || !Settings.canDrawOverlays(MainActivity.this)) {
                new AlertDialog.Builder(MainActivity.this).setMessage(Idioma.t(MainActivity.this, R.string.t_allow_the_microphone_and_display)).setPositiveButton("OK", null).show();
                return;
            }
            startService(new Intent(MainActivity.this, TerminalService.class));
        } });
        botao(Idioma.t(MainActivity.this, R.string.t_close_terminal), new Runnable() { public void run() { stopService(new Intent(MainActivity.this, TerminalService.class)); } });

        botao(Idioma.t(MainActivity.this, R.string.t_repository) + prefs.getString("repositorio", Idioma.t(MainActivity.this, R.string.t_not_set)), new Runnable() { public void run() {
            pedir("repositorio", Idioma.t(MainActivity.this, R.string.t_repository_https_or_http_localho));
        } });
        botao(Idioma.t(MainActivity.this, R.string.t_wake_word) + (prefs.getString("ativacao", "").length() == 0 ? Idioma.t(MainActivity.this, R.string.t_none) : prefs.getString("ativacao", "")), new Runnable() { public void run() {
            pedir("ativacao", Idioma.t(MainActivity.this, R.string.t_only_run_phrases_that_start_with));
        } });
        botao(Idioma.t(MainActivity.this, R.string.t_restore_original_commands), new Runnable() { public void run() {
            Motor.instalarPadrao(MainActivity.this, true);
            recarregar();
        } });

        final List<String> ids = Motor.ordem(this);
        texto(Idioma.t(MainActivity.this, R.string.t_installed_commands) + ids.size() + Idioma.t(MainActivity.this, R.string.t_in_priority_order), 16, 0xFFFFFFFF);
        texto(Idioma.t(MainActivity.this, R.string.t_tap_a_name_documentation_and_per), 12, 0xFF888888);
        botao(Idioma.t(MainActivity.this, R.string.t_restore_original_order), new Runnable() { public void run() {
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
            if (!original) d.setNeutralButton(Idioma.t(MainActivity.this, R.string.t_permissions), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface x, int w) { permissoes(id, nome, fonte); }
            });
            d.show();
        } });
        l.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        if (!original) {
            Button x = new Button(this);
            x.setText("✕");
            x.setTextColor(0xFFFF6666);
            x.setContentDescription(Idioma.t(MainActivity.this, R.string.t_uninstall) + nome);
            x.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this).setTitle(Idioma.t(MainActivity.this, R.string.t_uninstall) + "\"" + nome + "\"?").setNegativeButton(Idioma.t(MainActivity.this, R.string.t_cancel), null)
                        .setPositiveButton(Idioma.t(MainActivity.this, R.string.t_uninstall_2), new DialogInterface.OnClickListener() {
                            public void onClick(DialogInterface d, int w) { Motor.apagarComando(MainActivity.this, id); recarregar(); }
                        }).show();
            } });
            l.addView(x, (int) (52 * getResources().getDisplayMetrics().density), -2);
        }
        for (final int passo : new int[]{-1, 1}) {
            Button s = new Button(this);
            s.setText(passo < 0 ? "▲" : "▼");
            s.setContentDescription((passo < 0 ? Idioma.t(MainActivity.this, R.string.t_move_up) : Idioma.t(MainActivity.this, R.string.t_move_down)) + nome);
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
        new AlertDialog.Builder(this).setTitle(Idioma.t(MainActivity.this, R.string.t_permissions_for) + nome)
                .setMultiChoiceItems(new String[]{Idioma.t(MainActivity.this, R.string.t_read_and_control_the_screen), Idioma.t(MainActivity.this, R.string.t_run_system_commands_and_root)},
                        new boolean[]{atuais.contains("tela"), atuais.contains("sistema")},
                        new DialogInterface.OnMultiChoiceClickListener() {
                            public void onClick(DialogInterface d, int qual, boolean marcado) {
                                Motor.permitir(MainActivity.this, id, chaves[qual], marcado);
                            }
                        })
                .setPositiveButton(Idioma.t(MainActivity.this, R.string.t_done), null)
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
            android.widget.Toast.makeText(this, Idioma.t(MainActivity.this, R.string.t_drag_audix_from_the_app_list_to), android.widget.Toast.LENGTH_LONG).show();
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
    private void seletor(final String tipo, final String titulo, final String padrao) {
        String atual = Plugins.escolhido(this, tipo);
        botao(titulo + ": " + (atual.length() > 0 ? atual : padrao), new Runnable() { public void run() {
            final java.util.ArrayList<String> l = new java.util.ArrayList<String>();
            l.add(padrao);
            java.util.Collections.addAll(l, Plugins.pasta(MainActivity.this, tipo).list());
            new AlertDialog.Builder(MainActivity.this).setTitle(titulo).setItems(l.toArray(new String[0]), new android.content.DialogInterface.OnClickListener() {
                public void onClick(android.content.DialogInterface d, int i) {
                    getSharedPreferences("audix", MODE_PRIVATE).edit().putString(tipo, i == 0 ? "" : l.get(i)).apply();
                    stopService(new android.content.Intent(MainActivity.this, TerminalService.class));
                    montar();
                }
            }).show();
        } });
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
        new AlertDialog.Builder(this).setTitle(titulo).setView(e).setNegativeButton(Idioma.t(MainActivity.this, R.string.t_cancel), null)
                .setPositiveButton(Idioma.t(MainActivity.this, R.string.t_save), new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        String v = e.getText().toString().trim();
                        if (chave.equals("repositorio") && v.length() > 0 && !Motor.enderecoPermitido(v)) {
                            android.widget.Toast.makeText(MainActivity.this, Idioma.t(MainActivity.this, R.string.t_use_https_http_only_on_localhost), android.widget.Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (v.length() == 0) prefs.edit().remove(chave).apply();
                        else prefs.edit().putString(chave, v).apply();
                        montar();
                    }
                }).show();
    }
}
