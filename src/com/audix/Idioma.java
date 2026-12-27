package com.audix;
import android.content.Context;
import java.util.Locale;
/** Ver TRADUCAO.md: todo texto novo precisa de pt, en e es. */
class Idioma {
    static String atual(Context c) {
        String s = c.getSharedPreferences("audix", Context.MODE_PRIVATE).getString("idioma", "");
        if (s.length() == 0) s = Locale.getDefault().getLanguage();
        return s.equals("pt") || s.equals("es") ? s : "en";
    }
    static String voz(Context c) { String s = atual(c); return s.equals("pt") ? "pt-BR" : s.equals("es") ? "es-ES" : "en-US"; }
    /** Nome (tipo "nomes") ou documentação (tipo "docs") traduzidos de um comando original. */
    static String trad(Context c, String tipo, String id, String padrao) {
        String s = atual(c);
        if (s.equals("pt") || !Motor.ehOriginal(c, id)) return padrao;
        try { return new org.json.JSONObject(Motor.asset(c, "traducao.json")).getJSONObject(tipo).getJSONArray(id).getString(s.equals("es") ? 1 : 0); }
        catch (org.json.JSONException e) { return padrao; }
    }
    static String t(Context c, String pt, String en, String es) { String s = atual(c); return s.equals("pt") ? pt : s.equals("es") ? es : en; }
}
