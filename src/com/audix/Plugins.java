package com.audix;
import android.content.Context;
import android.media.*;
import android.os.Handler;
import android.webkit.*;
import java.io.*;
import java.nio.*;
import java.util.zip.*;

/** Reconhecedores (.audix_sc) e geradores de fala (.audix_sg). */
class Plugins {
    static File pasta(Context c, String tipo) { File f = new File(c.getFilesDir(), tipo); f.mkdirs(); return f; }
    static String escolhido(Context c, String tipo) {
        String n = c.getSharedPreferences("audix", 0).getString(tipo, "");
        return new File(pasta(c, tipo), n).isFile() ? n : "";
    }
    /** [idioma].ext ou other.ext do plugin escolhido; nome null lê a própria entrada. */
    static byte[] ler(Context c, String tipo, String ext) throws Exception {
        try (ZipFile z = new ZipFile(new File(pasta(c, tipo), escolhido(c, tipo)))) {
            ZipEntry e = z.getEntry(Idioma.atual(c) + ext);
            if (e == null) e = z.getEntry("other" + ext);
            return Motor.tudo(z.getInputStream(e));
        }
    }

    interface Fala { void ouviu(String s); boolean surdo(); void erro(String e); }

    static class Reconhecedor extends Thread {
        private final Context c; private final Fala f; private final Handler h = new Handler(android.os.Looper.getMainLooper());
        private volatile boolean vivo = true;
        private final ByteArrayOutputStream som = new ByteArrayOutputStream();
        Reconhecedor(Context c, Fala f) { this.c = c; this.f = f; start(); }
        void parar() { vivo = false; }
        @Override public void run() {
            AudioRecord mic = null;
            try {
                long intervalo = 100;
                try (ZipFile z = new ZipFile(new File(pasta(c, "sc"), escolhido(c, "sc")))) {
                    intervalo = new org.json.JSONObject(new String(Motor.tudo(z.getInputStream(z.getEntry("manifest.json"))), "UTF-8")).optLong("intervalo", 100);
                }
                Class<?> k = ((ClassLoader) Class.forName("dalvik.system.InMemoryDexClassLoader").getConstructor(ByteBuffer.class, ClassLoader.class)
                        .newInstance(ByteBuffer.wrap(ler(c, "sc", ".dex")), c.getClassLoader())).loadClass("Speach_Recognition");
                Object r = k.newInstance();
                k.getMethod("init").invoke(r);
                java.lang.reflect.Method frame = k.getMethod("frame", short[].class);
                mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 64000);
                mic.startRecording();
                final AudioRecord m = mic;
                Thread captura = new Thread() { public void run() {
                    byte[] b = new byte[3200];
                    while (vivo) { int n = m.read(b, 0, b.length); if (n <= 0) break; synchronized (som) { som.write(b, 0, n); } }
                } };
                captura.start();
                while (vivo) {
                    Thread.sleep(Math.max(1, intervalo));
                    byte[] b;
                    synchronized (som) { b = som.toByteArray(); som.reset(); }
                    if (f.surdo()) b = new byte[0];
                    short[] pcm = new short[b.length / 2];
                    ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
                    final String s = (String) frame.invoke(r, (Object) pcm);
                    if (s != null && s.trim().length() > 0) h.post(new Runnable() { public void run() { if (vivo) f.ouviu(s.trim()); } });
                }
            } catch (final Throwable e) {
                h.post(new Runnable() { public void run() { f.erro(String.valueOf(e.getCause() != null ? e.getCause() : e)); } });
            } finally { vivo = false; if (mic != null) mic.release(); }
        }
    }

    /** O js define falar(texto, idioma) e chama Audix.fim() ao terminar o som. */
    static class Gerador {
        volatile boolean falando;
        private final WebView w; private final String idioma; private boolean pronto; private String espera;
        Gerador(Context c) throws Exception {
            idioma = Idioma.voz(c);
            String js = new String(ler(c, "sg", ".js"), "UTF-8");
            w = new WebView(c);
            w.getSettings().setJavaScriptEnabled(true);
            w.getSettings().setMediaPlaybackRequiresUserGesture(false);
            w.addJavascriptInterface(new Object() { @JavascriptInterface public void fim() { falando = false; } }, "Audix");
            w.setWebViewClient(new WebViewClient() { @Override public void onPageFinished(WebView v, String u) {
                pronto = true; if (espera != null) falar(espera); espera = null; } });
            w.loadDataWithBaseURL("https://audix.local/", "<script>" + js.replace("</script", "<\\/script") + "</script>", "text/html", "UTF-8", null);
        }
        void falar(String s) {
            falando = true;
            if (!pronto) { espera = s; return; }
            w.evaluateJavascript("falar(" + org.json.JSONObject.quote(s) + ",'" + idioma + "')", null);
        }
        void fechar() { falando = false; w.destroy(); }
    }
}
