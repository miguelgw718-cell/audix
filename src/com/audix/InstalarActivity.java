package com.audix;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Toast;
import java.io.File;

/** "Abrir com audix": instala um .audix. Qualquer app pode chamar esta tela, por isso sempre pede confirmação. */
public class InstalarActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        try {
            Uri u = getIntent().getData();
            String arquivo = u.getLastPathSegment();
            if ("content".equals(u.getScheme())) {
                Cursor c = getContentResolver().query(u, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
                if (c != null) { if (c.moveToFirst()) arquivo = c.getString(0); c.close(); }
            }
            final String baixo = arquivo == null ? "" : arquivo.toLowerCase();
            if (baixo.endsWith(".audix_sc") || baixo.endsWith(".audix_sg") || baixo.endsWith(".audixt")) { plugin(u, new File(arquivo).getName(), baixo.endsWith(".audixt") ? "xt" : baixo.substring(baixo.length() - 2)); return; }
            if (arquivo == null || !arquivo.toLowerCase().endsWith(".audix")) { fim(Idioma.t(InstalarActivity.this, R.string.t_this_file_is_not_a_audix)); return; }
            final String codigo = new String(Motor.tudo(getContentResolver().openInputStream(u)), "UTF-8");
            String nome = Motor.nomeDe(codigo);
            if (nome == null || !codigo.contains("comando")) { fim(Idioma.t(InstalarActivity.this, R.string.t_invalid_audix_file)); return; }
            String limpo = arquivo.substring(0, arquivo.length() - 6).replaceAll(".*/", "").replaceAll("[^\\p{L}\\p{N} _-]", "_");
            final String id = limpo.length() == 0 ? "comando" : limpo;
            Motor.instalarPadrao(this, false);
            final File destino = new File(Motor.pasta(this), id + ".audix");
            new AlertDialog.Builder(this)
                    .setTitle((destino.exists() ? Idioma.t(InstalarActivity.this, R.string.t_replace_the_command) : Idioma.t(InstalarActivity.this, R.string.t_install_the_command)) + nome + "\"?")
                    .setMessage(Idioma.t(InstalarActivity.this, R.string.t_it_can_read_and_change_your_file) + Motor.documentacaoDe(codigo))
                    .setPositiveButton(Idioma.t(InstalarActivity.this, destino.exists() ? R.string.t_update : R.string.t_install), new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            try {
                                Motor.salvarComando(InstalarActivity.this, id, codigo);
                                if (TerminalService.instancia != null)
                                    startService(new Intent(InstalarActivity.this, TerminalService.class).setAction("recarregar"));
                                fim(Idioma.t(InstalarActivity.this, R.string.t_command_installed));
                            } catch (Exception e) { fim(Idioma.t(InstalarActivity.this, R.string.t_install_failed) + e.getMessage()); }
                        }
                    })
                    .setNegativeButton("Cancelar", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { finish(); }
                    })
                    .setOnCancelListener(new DialogInterface.OnCancelListener() {
                        public void onCancel(DialogInterface d) { finish(); }
                    })
                    .show();
        } catch (Exception e) {
            fim(Idioma.t(InstalarActivity.this, R.string.t_could_not_open_the_file));
        }
    }
    private void fim(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
        finish();
    }

    /** O arquivo vai primeiro para o cache: nada é instalado (nem sobrescrito) antes do sim. */
    private void plugin(final Uri u, final String nome, final String tipo) throws Exception {
        final File temp = new File(getCacheDir(), "instalar.tmp");
        try (java.io.FileOutputStream o = new java.io.FileOutputStream(temp)) {
            o.write(Motor.tudo(getContentResolver().openInputStream(u)));
        }
        final File destino;
        if (tipo.equals("xt")) {
            String id = Idioma.manifesto(temp).optString("idioma");
            if (!id.matches("[a-z]{2,3}(-[A-Za-z0-9]+)*") || id.matches("pt|en|es")) { temp.delete(); fim("Invalid .audixt: " + nome); return; }
            destino = Idioma.pacote(this, id);
        } else destino = new File(Plugins.pasta(this, tipo), nome);
        final int acao = destino.exists() ? R.string.t_update : R.string.t_install;
        new AlertDialog.Builder(this).setTitle(Idioma.t(this, acao) + ": " + nome)
            .setMessage(Idioma.t(this, R.string.t_this_file_runs_code_with_audix_s))
            .setPositiveButton(Idioma.t(this, acao), new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface d, int i) {
                    if (!temp.renameTo(destino)) { fim(Idioma.t(InstalarActivity.this, R.string.t_install_failed) + nome); return; }
                    if (tipo.equals("xt")) Motor.instalarPadrao(InstalarActivity.this, true);
                    fim("OK: " + nome);
                }
            })
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener(new DialogInterface.OnDismissListener() { public void onDismiss(DialogInterface d) { finish(); } })
            .show();
    }
}
