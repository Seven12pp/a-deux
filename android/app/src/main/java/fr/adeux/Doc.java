package fr.adeux;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Dessin partagé qui se fusionne sans conflit. Même format que la classe Doc de docs/index.html. */
final class Doc {
    static final class Stroke {
        String id; long t; String color; int w; int[] p; boolean live;
        @Override public String toString() {
            StringBuilder b = new StringBuilder(id).append('|').append(t).append('|').append(color).append('|').append(w).append('|');
            for (int i = 0; i < p.length; i++) { if (i > 0) b.append(','); b.append(p[i]); }
            return b.toString();
        }
    }

    long clear, clock;
    final Map<String, Stroke> strokes = new HashMap<>();
    final TreeMap<String, Long> deleted = new TreeMap<>();

    static int[] points(String s) {
        if (s.isEmpty()) return new int[0];
        String[] f = s.split(",");
        int[] p = new int[f.length & ~1];
        for (int i = 0; i < p.length; i++) p[i] = Integer.parseInt(f[i]);
        return p;
    }

    static Stroke parse(String r) {
        String[] f = r.split("\\|", -1);
        Stroke s = new Stroke();
        s.id = f[0]; s.t = Long.parseLong(f[1]); s.color = f[2]; s.w = Integer.parseInt(f[3]); s.p = points(f[4]);
        return s;
    }

    boolean merge(String txt) {
        String[] lines = txt.split("\n");
        if (!lines[0].equals("v1")) return false;
        boolean ch = false;
        for (int i = 1; i < lines.length; i++) if (!lines[i].isEmpty()) ch |= event(lines[i]);
        return ch;
    }

    /** C = tout effacer, D = supprimer un trait, S = ajouter un trait. */
    boolean event(String l) {
        String r = l.substring(1);
        switch (l.charAt(0)) {
            case 'C': return doClear(Long.parseLong(r));
            case 'D': { String[] f = r.split("\\|"); return del(f[0], Long.parseLong(f[1])); }
            case 'S': return add(parse(r));
            default: return false;
        }
    }

    boolean add(Stroke s) {
        clock = Math.max(clock, s.t);
        if (s.t <= clear || deleted.containsKey(s.id) || strokes.containsKey(s.id)) return false;
        strokes.put(s.id, s);
        return true;
    }

    boolean del(String id, long t) {
        clock = Math.max(clock, t);
        if (t <= clear || deleted.containsKey(id)) return false;
        deleted.put(id, t);
        strokes.remove(id);
        return true;
    }

    boolean doClear(long t) {
        clock = Math.max(clock, t);
        if (t <= clear) return false;
        clear = t;
        for (Iterator<Stroke> i = strokes.values().iterator(); i.hasNext();) if (i.next().t <= t) i.remove();
        for (Iterator<Long> i = deleted.values().iterator(); i.hasNext();) if (i.next() <= t) i.remove();
        return true;
    }

    List<Stroke> sorted() {
        List<Stroke> l = new ArrayList<>(strokes.values());
        l.sort((a, b) -> a.t != b.t ? Long.compare(a.t, b.t) : a.id.compareTo(b.id));
        return l;
    }

    @Override public String toString() {
        StringBuilder b = new StringBuilder("v1\nC").append(clear);
        for (Map.Entry<String, Long> e : deleted.entrySet()) b.append("\nD").append(e.getKey()).append('|').append(e.getValue());
        for (Stroke s : sorted()) b.append("\nS").append(s);
        return b.toString();
    }
}
