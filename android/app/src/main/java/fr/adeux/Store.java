package fr.adeux;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Source unique du dessin, commune au widget, au service et à l'éditeur. */
final class Store {
    private static Doc doc;
    private static final Map<String, Doc.Stroke> live = new HashMap<>();
    private static final Map<String, Long> liveAt = new HashMap<>();

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("adeux", Context.MODE_PRIVATE); }
    static String code(Context c) { return prefs(c).getString("code", ""); }
    private static File file(Context c) { return new File(c.getFilesDir(), "dessin.txt"); }

    private static Doc doc(Context c) {
        if (doc == null) {
            doc = new Doc();
            try { doc.merge(new String(Files.readAllBytes(file(c).toPath()), StandardCharsets.UTF_8)); } catch (Exception ignored) { }
        }
        return doc;
    }

    static synchronized boolean setCode(Context c, String code) {
        if (code.equals(code(c))) return false;
        prefs(c).edit().putString("code", code).commit();
        doc = new Doc();
        live.clear(); liveAt.clear();
        save(c);
        return true;
    }

    static synchronized String text(Context c) { return doc(c).toString(); }

    static synchronized boolean merge(Context c, String s) {
        boolean ch = doc(c).merge(s);
        if (ch) save(c);
        return ch;
    }

    static synchronized boolean clear(Context c) {
        Doc d = doc(c);
        if (d.strokes.isEmpty()) return false;
        d.doClear(d.clock + 1);
        live.clear(); liveAt.clear();
        save(c);
        return true;
    }

    /** Événement en direct reçu de l'autre téléphone. Renvoie vrai s'il faut redessiner. */
    static synchronized boolean event(Context c, String l) {
        char k = l.charAt(0);
        if (k == 'P') {
            String[] f = l.substring(1).split("\\|", -1);
            Doc d = doc(c);
            if (d.strokes.containsKey(f[0]) || d.deleted.containsKey(f[0])) return false;
            Doc.Stroke s = live.get(f[0]);
            if (s == null) {
                s = new Doc.Stroke();
                s.id = f[0]; s.t = Long.parseLong(f[1]); s.color = f[2]; s.w = Integer.parseInt(f[3]); s.p = new int[0];
                live.put(s.id, s);
            }
            int from = Integer.parseInt(f[4]);
            int[] add = Doc.points(f[5]);
            if (from <= s.p.length) {
                int[] p = java.util.Arrays.copyOf(s.p, from + add.length);
                System.arraycopy(add, 0, p, from, add.length);
                s.p = p;
            }
            liveAt.put(s.id, System.currentTimeMillis());
            return true;
        }
        if (k != 'S' && k != 'D' && k != 'C') return false;
        if (k == 'C') { live.clear(); liveAt.clear(); }
        else { String id = l.substring(1, l.indexOf('|')); live.remove(id); liveAt.remove(id); }
        boolean ch = doc(c).event(l);
        if (ch) save(c);
        return ch;
    }

    static synchronized List<Doc.Stroke> visible(Context c) {
        long old = System.currentTimeMillis() - 6000;
        liveAt.entrySet().removeIf(e -> { if (e.getValue() < old) { live.remove(e.getKey()); return true; } return false; });
        List<Doc.Stroke> l = new ArrayList<>(doc(c).sorted());
        for (Doc.Stroke s : live.values()) {
            Doc.Stroke x = new Doc.Stroke();
            x.id = s.id; x.t = s.t; x.color = s.color; x.w = s.w; x.p = s.p; x.live = true;
            l.add(x);
        }
        return l;
    }

    private static void save(Context c) {
        File tmp = new File(c.getFilesDir(), "dessin.tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            o.write(doc.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { return; }
        tmp.renameTo(file(c));
    }
}
