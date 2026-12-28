package com.audix;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.webkit.ValueCallback;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.LinkedBlockingQueue;
import org.json.JSONObject;

/** O terminal por voz: roda em primeiro plano, ouve, mostra a janela e entrega o texto aos comandos. */
public class TerminalService extends Service implements RecognitionListener {
    static TerminalService instancia;
    private static final String CANCELADO = "\u0000";

    private final Handler h = new Handler(Looper.getMainLooper());
    private final LinkedBlockingQueue<String> respostas = new LinkedBlockingQueue<String>();
    private SpeechRecognizer rec;
    private TextToSpeech tts;
    private Plugins.Reconhecedor sc;
    private Plugins.Gerador sg;
    private Motor motor;
    private boolean ligado, ouvindo, ocupado;
    private volatile boolean aguardando, falando;
    private int posicao; // 0 = embaixo
    private LinearLayout janela;
    private WindowManager.LayoutParams params, bolhaParams;
    private TextView ocultar;
    private Microfone bolha;
    private TextView ouvido, resultado;
    private Microfone microfone;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        instancia = this;
        aviso();
        motor = new Motor(this);
        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            public void onInit(int status) { if (status == TextToSpeech.SUCCESS) tts.setLanguage(Locale.forLanguageTag(Idioma.voz(TerminalService.this))); }
        });
        criarJanela();
        devolverSom.run();
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? null : i.getAction();
        if ("sair".equals(a)) stopSelf();
        else if ("alternar".equals(a)) ligar(!ligado);
        else if ("recarregar".equals(a)) motor.recarregar();
        else ligar(true);
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        if (sc != null) sc.parar();
        if (sg != null) sg.fechar();
        h.removeCallbacksAndMessages(null);
        ligado = false;
        respostas.offer(CANCELADO);
        pararEscuta();
        h.removeCallbacks(devolverSom);
        devolverSom.run();
        if (tts != null) tts.shutdown();
        if (motor != null) motor.fechar();
        if (janela != null && janela.getParent() != null) gerente().removeView(janela);
        if (bolha != null && bolha.getParent() != null) gerente().removeView(bolha);
        instancia = null;
        super.onDestroy();
    }

    void ligar(boolean v) {
        ligado = v;
        if (v) { mostrar(Idioma.t(TerminalService.this, R.string.t_say_a_command)); ouvir(100); }
        else {
            if (sc != null) { sc.parar(); sc = null; }
            if (sg != null) { sg.fechar(); sg = null; }
            if (aguardando) respostas.offer(CANCELADO);
            pararEscuta();
            ouvido.setText(Idioma.t(TerminalService.this, R.string.t_terminal_off));
        }
        ocultar.setVisibility(v ? View.GONE : View.VISIBLE); // só dá para ocultar pelo botão com o terminal desligado
        if (bolha != null) bolha.invalidate();
        microfone.invalidate();
        aviso();
    }

    // ---------- notificação (canal criado por reflexão: API 26) ----------
    private void aviso() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            Class<?> canal = Class.forName("android.app.NotificationChannel");
            Object c = canal.getConstructor(String.class, CharSequence.class, int.class).newInstance("audix", Idioma.t(TerminalService.this, R.string.t_audix_terminal), 2);
            NotificationManager.class.getMethod("createNotificationChannel", canal).invoke(nm, c);
            Notification.Builder b = new Notification.Builder(this);
            Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, "audix");
            b.setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("audix")
                    .setContentText(ligado ? Idioma.t(TerminalService.this, R.string.t_listening) : Idioma.t(TerminalService.this, R.string.t_off_2)).setOngoing(true)
                    .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), 0x04000000))
                    .addAction(0, ligado ? Idioma.t(TerminalService.this, R.string.t_turn_off) : Idioma.t(TerminalService.this, R.string.t_turn_on), acao("alternar", 1))
                    .addAction(0, Idioma.t(TerminalService.this, R.string.t_close), acao("sair", 2));
            startForeground(1, b.build());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
    private PendingIntent acao(String a, int n) {
        return PendingIntent.getService(this, n, new Intent(this, TerminalService.class).setAction(a), 0x04000000); // FLAG_IMMUTABLE
    }

    // ---------- janela inferior e bolinha ----------
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private WindowManager gerente() { return (WindowManager) getSystemService(Context.WINDOW_SERVICE); }
    private int larguraJanela() { return getResources().getDisplayMetrics().widthPixels - dp(24); }

    private WindowManager.LayoutParams flutuante(int largura, int altura, int gravidade) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(largura, altura, 2038 /* TYPE_APPLICATION_OVERLAY */,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT);
        p.gravity = gravidade;
        return p;
    }
    private GradientDrawable forma(int cor, int raio) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(cor);
        g.setCornerRadius(dp(raio));
        return g;
    }
    private TextView botaoTopo(String s, String descricao, View.OnClickListener acao) {
        TextView b = new TextView(this);
        b.setText(s);
        b.setContentDescription(descricao);
        b.setTextColor(0xFF22E06B);
        b.setTextSize(13);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(6), dp(14), dp(6));
        b.setBackground(forma(0xFF1C1C1C, 14));
        b.setOnClickListener(acao);
        return b;
    }

    private void criarJanela() {
        janela = new LinearLayout(this);
        janela.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable fundo = new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xFF555555, 0xFF000000});
        fundo.setCornerRadius(dp(24));
        janela.setBackground(fundo);
        janela.setPadding(dp(10), dp(8), dp(10), dp(10));

        LinearLayout topo = new LinearLayout(this);
        topo.setGravity(Gravity.END);
        topo.addView(botaoTopo("repo", Idioma.t(TerminalService.this, R.string.t_set_repository), new View.OnClickListener() {
            public void onClick(View v) {
                startActivity(new Intent(TerminalService.this, MainActivity.class).putExtra("repo", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        }));
        ocultar = botaoTopo(Idioma.t(TerminalService.this, R.string.t_hide), Idioma.t(TerminalService.this, R.string.t_hide_window), new View.OnClickListener() {
            public void onClick(View v) { minimizar(true); }
        });
        LinearLayout.LayoutParams margem = new LinearLayout.LayoutParams(-2, -2);
        margem.leftMargin = dp(8);
        topo.addView(ocultar, margem);
        final TextView marca = new TextView(this);
        marca.setSingleLine(true);
        marca.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        new Runnable() {
            public void run() {
                String pasta = getSharedPreferences("audix", MODE_PRIVATE).getString("pasta",
                        android.os.Environment.getExternalStorageDirectory().getAbsolutePath());
                String prompt = "audix:" + pasta + (Motor.emRoot ? " #" : " $");
                if (!prompt.contentEquals(marca.getText())) marca.setText(prompt);
                h.postDelayed(this, 500);
            }
        }.run();
        marca.setTextColor(0xFF22E06B);
        marca.setTextSize(16);
        janela.addView(marca, new LinearLayout.LayoutParams(-1, -2));
        janela.addView(topo, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout corpo = new LinearLayout(this);
        corpo.setGravity(Gravity.CENTER_VERTICAL);
        microfone = new Microfone(this, false);
        microfone.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { ligar(!ligado); } });
        corpo.addView(microfone, dp(60), dp(60));
        LinearLayout textos = new LinearLayout(this);
        textos.setOrientation(LinearLayout.VERTICAL);
        textos.setPadding(dp(8), 0, dp(4), 0);
        ouvido = new TextView(this);
        ouvido.setTextColor(0xFFFFFFFF);
        ouvido.setTextSize(15);
        ouvido.setMaxLines(2);
        resultado = new TextView(this);
        resultado.setTextColor(0xFF22E06B);
        resultado.setTextSize(13);
        ScrollView rolagem = new ScrollView(this) {
            @Override protected void onMeasure(int w, int alt) { super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(dp(130), View.MeasureSpec.AT_MOST)); }
        };
        rolagem.addView(resultado);
        textos.addView(ouvido);
        textos.addView(rolagem);
        corpo.addView(textos, new LinearLayout.LayoutParams(0, -2, 1));
        janela.addView(corpo, new LinearLayout.LayoutParams(-1, -2));

        params = flutuante(larguraJanela(), -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        params.y = dp(10);
        criarBolha();
        if (android.provider.Settings.canDrawOverlays(this)) gerente().addView(janela, params);
    }

    private void criarBolha() {
        bolha = new Microfone(this, true);
        bolha.setContentDescription(Idioma.t(TerminalService.this, R.string.t_open_the_audix_window));
        bolhaParams = flutuante(dp(68), dp(68), Gravity.BOTTOM | Gravity.RIGHT);
        bolhaParams.x = dp(12);
        bolhaParams.y = dp(90);
        // toque abre a janela; arrastar muda a bolinha de lugar
        bolha.setOnTouchListener(new View.OnTouchListener() {
            private float x0, y0;
            private int px, py;
            private boolean arrastou;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    x0 = e.getRawX(); y0 = e.getRawY(); px = bolhaParams.x; py = bolhaParams.y; arrastou = false;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    float dx = e.getRawX() - x0, dy = e.getRawY() - y0;
                    if (Math.abs(dx) > dp(8) || Math.abs(dy) > dp(8)) arrastou = true;
                    if (arrastou) {
                        bolhaParams.x = Math.max(0, px - (int) dx);
                        bolhaParams.y = Math.max(0, py - (int) dy);
                        gerente().updateViewLayout(bolha, bolhaParams);
                    }
                } else if (e.getAction() == MotionEvent.ACTION_UP && !arrastou) v.performClick();
                return true;
            }
        });
        bolha.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { minimizar(false); } });
    }

    private void minimizar(boolean sim) {
        if (!android.provider.Settings.canDrawOverlays(this)) return;
        View sai = sim ? janela : bolha, entra = sim ? bolha : janela;
        if (sai.getParent() != null) gerente().removeView(sai);
        if (entra.getParent() == null) gerente().addView(entra, sim ? bolhaParams : params);
        entra.setVisibility(View.VISIBLE);
    }

    /** subir, descer, ocultar, mostrar, topo, restaurar */
    void janela(String o) {
        if (o.equals("ocultar")) { minimizar(true); return; }
        if (o.equals("mostrar")) { minimizar(false); return; }
        if (janela.getParent() == null) return;
        int altura = getResources().getDisplayMetrics().heightPixels;
        if (o.equals("topo")) params.y = altura - dp(210); // temporário: não muda a posição escolhida
        else {
            if (!o.equals("restaurar")) posicao = Math.max(0, Math.min(altura - dp(200), posicao + (o.equals("subir") ? altura / 4 : -altura / 4)));
            params.y = posicao + dp(10);
        }
        params.width = larguraJanela();
        gerente().updateViewLayout(janela, params);
    }

    /** Esconde a janela (ou a bolinha) enquanto um gesto acontece. */
    void piscarJanela(long ms) {
        final View v = janela.getParent() != null ? janela : bolha;
        if (v.getVisibility() != View.VISIBLE) return;
        v.setVisibility(View.INVISIBLE);
        h.postDelayed(new Runnable() { public void run() { v.setVisibility(View.VISIBLE); } }, ms);
    }

    void mostrar(String s) { resultado.setText(s); }

    /** Microfone verde que brilha. Na bolinha, fundo preto e ">_" preto dentro do microfone. */
    private class Microfone extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean bolinha;
        Microfone(Context c, boolean bolinha) { super(c); this.bolinha = bolinha; setContentDescription(Idioma.t(TerminalService.this, R.string.t_turn_the_terminal_on_or_off)); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), meio = w / 2f;
            float u = w / (bolinha ? 27f : 28f); // unidade do desenho
            if (bolinha) {
                p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(0xFF000000);
                c.drawCircle(meio, meio, meio, p);
            }
            boolean aceso = ligado || bolinha;
            if (aceso) { // brilho pulsando
                double fase = (SystemClock.uptimeMillis() % 1600) / 1600.0 * 2 * Math.PI;
                int forca = (int) ((ouvindo ? 150 : 90) + 50 * Math.sin(fase));
                p.setStyle(Paint.Style.FILL);
                p.setShader(new RadialGradient(meio, meio, meio, (forca << 24) | 0x22FF77, 0x0022FF77, Shader.TileMode.CLAMP));
                c.drawCircle(meio, meio, meio, p);
                p.setShader(null);
                postInvalidateDelayed(60);
            }
            float topo = meio - (bolinha ? 11f : 10f) * u;
            p.setColor(aceso ? 0xFF22FF77 : 0xFF6B6B6B);
            p.setStyle(Paint.Style.FILL);
            float larg = (bolinha ? 6.5f : 4f) * u;
            c.drawRoundRect(new RectF(meio - larg, topo, meio + larg, topo + 13 * u), larg * 0.8f, larg * 0.8f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.8f * u);
            p.setStrokeCap(Paint.Cap.ROUND);
            float raio = larg + 2.6f * u;
            c.drawArc(new RectF(meio - raio, topo + 2 * u, meio + raio, topo + 15.5f * u), 0, 180, false, p);
            c.drawLine(meio, topo + 15.5f * u, meio, topo + 19 * u, p);
            c.drawLine(meio - 4 * u, topo + 19.5f * u, meio + 4 * u, topo + 19.5f * u, p);
            p.setStrokeCap(Paint.Cap.BUTT);
            if (bolinha) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(0xFF000000);
                p.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
                p.setTextSize(8.5f * u);
                p.setTextAlign(Paint.Align.CENTER);
                c.drawText(">_", meio, topo + 9.2f * u, p);
            }
        }
    }

    // ---------- voz ----------
    // notificação no mudo enquanto ouve; a marca salva permite restaurar mesmo se o app for fechado à força
    private final Runnable devolverSom = new Runnable() {
        public void run() {
            android.content.SharedPreferences p = getSharedPreferences("audix", MODE_PRIVATE);
            if (p.getBoolean("mudo", false) && ajustarNotificacao(android.media.AudioManager.ADJUST_UNMUTE))
                p.edit().remove("mudo").apply();
        }
    };
    private boolean ajustarNotificacao(int ajuste) {
        try {
            ((android.media.AudioManager) getSystemService(AUDIO_SERVICE))
                    .adjustStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION, ajuste, 0);
            return true;
        } catch (SecurityException semPermissao) { return false; } // ex.: modo Não perturbe
    }
    private void silenciar() {
        h.removeCallbacks(devolverSom);
        android.media.AudioManager a = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        if (!a.isStreamMute(android.media.AudioManager.STREAM_NOTIFICATION) && ajustarNotificacao(android.media.AudioManager.ADJUST_MUTE))
            getSharedPreferences("audix", MODE_PRIVATE).edit().putBoolean("mudo", true).apply();
    }
    private final Runnable iniciarEscuta = new Runnable() {
        public void run() {
            if (!ligado || ouvindo || falando || (ocupado && !aguardando)) return;
            if (Plugins.escolhido(TerminalService.this, "sc").length() > 0) {
                if (sc == null) sc = new Plugins.Reconhecedor(TerminalService.this, new Plugins.Fala() {
                    public void ouviu(String s) { if (ligado && !surdo()) frase(s); }
                    public boolean surdo() { return falando || (ocupado && !aguardando); }
                    public void erro(String e) { mostrar(".audix_sc: " + e); }
                });
                return;
            }
            if (!SpeechRecognizer.isRecognitionAvailable(TerminalService.this)) {
                mostrar(Idioma.t(TerminalService.this, R.string.t_install_or_enable_google_speech));
                return;
            }
            if (rec == null) {
                rec = SpeechRecognizer.createSpeechRecognizer(TerminalService.this);
                rec.setRecognitionListener(TerminalService.this);
            }
            silenciar();
            ouvindo = true;
            microfone.invalidate();
            rec.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Idioma.voz(TerminalService.this))
                    .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName()));
        }
    };
    private void ouvir(long ms) { h.removeCallbacks(iniciarEscuta); h.postDelayed(iniciarEscuta, ms); }
    private void pararEscuta() {
        h.removeCallbacks(iniciarEscuta);
        if (rec != null) { rec.destroy(); rec = null; }
        ouvindo = false;
        if (microfone != null) microfone.invalidate();
        h.postDelayed(devolverSom, 700); // espera o bipe de fim passar
    }

    void falar(final String texto) {
        final String s = texto.replace('_', ' '); // "system_ext" é lido como "system ext"
        falando = true;
        h.post(new Runnable() {
            public void run() {
                pararEscuta(); // para não ouvir a própria voz
                if (Plugins.escolhido(TerminalService.this, "sg").length() > 0) {
                    try { if (sg == null) sg = new Plugins.Gerador(TerminalService.this); sg.falar(s); }
                    catch (Exception e) { mostrar(".audix_sg: " + e); }
                } else tts.speak(s.length() > 3500 ? s.substring(0, 3500) : s, TextToSpeech.QUEUE_ADD, null, "audix");
                h.postDelayed(fimDaFala, 600);
            }
        });
    }
    private final Runnable fimDaFala = new Runnable() {
        public void run() {
            if ((tts.isSpeaking() || (sg != null && sg.falando))) h.postDelayed(this, 300);
            else { falando = false; ouvir(200); }
        }
    };

    /** Chamado pela thread da ponte: espera a próxima frase. null = cancelado. */
    String pedirEntrada(final String pergunta) throws InterruptedException {
        respostas.clear();
        if (!ligado) return null;
        aguardando = true;
        boolean emVozAlta = "1".equals(getSharedPreferences("audix", MODE_PRIVATE).getString("falar", ""));
        if (emVozAlta && pergunta.length() > 0) falar(pergunta); // a escuta começa quando a fala terminar
        h.post(new Runnable() { public void run() { if (pergunta.length() > 0) mostrar(pergunta); ouvir(150); } });
        String r = respostas.take();
        aguardando = false;
        return r.equals(CANCELADO) ? null : r;
    }

    private void frase(String texto) {
        SharedPreferences p = getSharedPreferences("audix", MODE_PRIVATE);
        String chave = Motor.semAcento(p.getString("ativacao", "").trim());
        String n = Motor.semAcento(texto);
        if (chave.length() > 0 && !aguardando) {
            if (!n.equals(chave) && !n.startsWith(chave + " ")) return;
            texto = texto.substring(Math.min(texto.length(), chave.length())).trim();
            n = Motor.semAcento(texto);
            if (texto.length() == 0) return;
        }
        ouvido.setText(texto);
        // quando um comando espera resposta, ele não passa pelos .audix: desliga direto
        if (aguardando && (n.equals("desligar terminal") || n.equals("parar de ouvir") || n.equals("stop listening") || n.equals("dejar de escuchar"))) { ligar(false); return; }
        if (aguardando) {
            aguardando = false;
            respostas.offer(n.equals("cancelar") ? CANCELADO : texto);
            return;
        }
        if (ocupado) return;
        ocupado = true;
        motor.executar(texto, new ValueCallback<JSONObject>() {
            public void onReceiveValue(JSONObject r) {
                ocupado = false;
                String s = r.optString("saida");
                if (s.length() > 0) mostrar(s);
                ouvir(200);
            }
        });
    }

    @Override public void onResults(Bundle b) {
        ouvindo = false;
        microfone.invalidate();
        ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (l != null && !l.isEmpty() && l.get(0).trim().length() > 0) frase(l.get(0).trim());
        ouvir(250);
    }
    @Override public void onError(int erro) {
        ouvindo = false;
        microfone.invalidate();
        if (erro == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) { devolverSom.run(); mostrar(Idioma.t(TerminalService.this, R.string.t_allow_the_microphone_in_the_audi)); return; }
        if (erro != SpeechRecognizer.ERROR_NO_MATCH && erro != SpeechRecognizer.ERROR_SPEECH_TIMEOUT && rec != null) {
            rec.destroy();
            rec = null;
        }
        ouvir(erro == SpeechRecognizer.ERROR_NETWORK || erro == SpeechRecognizer.ERROR_SERVER ? 3000 : 500);
    }
    @Override public void onReadyForSpeech(Bundle b) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float v) {}
    @Override public void onBufferReceived(byte[] b) {}
    @Override public void onEndOfSpeech() {}
    @Override public void onPartialResults(Bundle b) {}
    @Override public void onEvent(int t, Bundle b) {}
}
