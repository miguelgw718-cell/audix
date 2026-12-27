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
            if (arquivo == null || !arquivo.toLowerCase().endsWith(".audix")) { fim("este arquivo não é um .audix"); return; }
            final String codigo = new String(Motor.tudo(getContentResolver().openInputStream(u)), "UTF-8");
            String nome = Motor.nomeDe(codigo);
            if (nome == null || !codigo.contains("comando")) { fim("arquivo .audix inválido"); return; }
            String limpo = arquivo.substring(0, arquivo.length() - 6).replaceAll(".*/", "").replaceAll("[^\\p{L}\\p{N} _-]", "_");
            final String id = limpo.length() == 0 ? "comando" : limpo;
            Motor.instalarPadrao(this, false);
            final File destino = new File(Motor.pasta(this), id + ".audix");
            new AlertDialog.Builder(this)
                    .setTitle((destino.exists() ? "Substituir o comando \"" : "Instalar o comando \"") + nome + "\"?")
                    .setMessage("Ele poderá ler e alterar seus arquivos. Tela e comandos do sistema só com a sua autorização. Instale só se confiar na origem.\n\n" + Motor.documentacaoDe(codigo))
                    .setPositiveButton("Instalar", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) {
                            try {
                                Motor.salvarComando(InstalarActivity.this, id, codigo);
                                if (TerminalService.instancia != null)
                                    startService(new Intent(InstalarActivity.this, TerminalService.class).setAction("recarregar"));
                                fim("comando instalado");
                            } catch (Exception e) { fim("falha ao instalar: " + e.getMessage()); }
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
            fim("não consegui abrir o arquivo");
        }
    }
    private void fim(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
        finish();
    }
}
