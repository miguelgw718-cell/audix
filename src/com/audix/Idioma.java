package com.audix;
import android.content.Context;
import java.util.Locale;
/** Ver TRADUCAO.md: todo texto novo precisa de pt, en e es. */
class Idioma {
    static String atual(Context c) {
        String s = c.getSharedPreferences("audix", Context.MODE_PRIVATE).getString("idioma", "");
        if (s.length() == 0) s = Locale.getDefault().getLanguage();
        return s.equals("pt") || s.equals("es") || pacote(c, s).isFile() ? s : "en";
    }
    static java.io.File pacote(Context c, String s) { return new java.io.File(Plugins.pasta(c, "xt"), s + ".audixt"); }
    static String voz(Context c) { String s = atual(c); if (pacote(c, s).isFile()) return s; return s.equals("pt") ? "pt-BR" : s.equals("es") ? "es-ES" : "en-US"; }
    /** Nome (tipo "nomes") ou documentação (tipo "docs") traduzidos de um comando original. */
    static String trad(Context c, String tipo, String id, String padrao) {
        String s = atual(c);
        if (pacote(c, s).isFile() && tipo.equals("nomes") && Motor.ehOriginal(c, id)) { org.json.JSONObject n = manifesto(pacote(c, s)).optJSONObject("nomes"); return n == null ? padrao : n.optString(id, padrao); }
        if (pacote(c, s).isFile() || s.equals("pt") || !Motor.ehOriginal(c, id)) return padrao;
        try { return new org.json.JSONObject(Motor.asset(c, "traducao.json")).getJSONObject(tipo).getJSONArray(id).getString(s.equals("es") ? 1 : 0); }
        catch (org.json.JSONException e) { return padrao; }
    }
    static String entrada(java.io.File f, String nome) {
        try (java.util.zip.ZipFile z = new java.util.zip.ZipFile(f)) { return new String(Motor.tudo(z.getInputStream(z.getEntry(nome))), "UTF-8"); }
        catch (Exception e) { return null; }
    }
    static org.json.JSONObject manifesto(java.io.File f) {
        try { return new org.json.JSONObject(entrada(f, "manifest.json")); } catch (Exception e) { return new org.json.JSONObject(); }
    }
    /** Texto pelo id do strings.xml: do .audixt escolhido ou dos recursos do app (inglês como padrão). */
    static String t(Context c, int id) {
        String s = atual(c);
        java.io.File p = pacote(c, s);
        if (p.isFile()) try {
            String chave = c.getResources().getResourceEntryName(id);
            org.w3c.dom.NodeList l = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new java.io.ByteArrayInputStream(entrada(p, "strings.xml").getBytes("UTF-8"))).getElementsByTagName("string");
            for (int i = 0; i < l.getLength(); i++) {
                org.w3c.dom.Element e = (org.w3c.dom.Element) l.item(i);
                if (e.getAttribute("name").equals(chave)) return limpar(e.getTextContent());
            }
        } catch (Exception ignorado) {}
        android.content.res.Configuration k = new android.content.res.Configuration(c.getResources().getConfiguration());
        k.setLocale(Locale.forLanguageTag(p.isFile() ? "en" : s));
        return c.createConfigurationContext(k).getString(id);
    }
    /** Mesmas regras de aspas e escapes do Android. */
    static String limpar(String s) {
        s = s.trim();
        if (s.length() > 1 && s.startsWith("\"") && s.endsWith("\"")) s = s.substring(1, s.length() - 1);
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) { c = s.charAt(++i); if (c == 'n') c = '\n'; else if (c == 't') c = '\t'; }
            b.append(c);
        }
        return b.toString();
    }
}
