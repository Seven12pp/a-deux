package fr.adeux;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Shader;
import java.util.List;

/** Dessine la carte de verre et les traits dans une seule image. */
final class Render {
    private static Bitmap glass;

    private static Bitmap glass(int n, float dp) {
        if (glass != null && glass.getWidth() == n) return glass;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        float r = 28 * dp, h = dp / 2;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // teinte sombre translucide : le fond d'écran reste visible
        p.setColor(0x73101426);
        c.drawRoundRect(0, 0, n, n, r, r, p);
        p.setColor(Color.WHITE);
        p.setShader(new LinearGradient(0, 0, n * .6f, n, new int[]{0x42FFFFFF, 0x0FFFFFFF, 0x1FFFFFFF}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(0, 0, n, n, r, r, p);
        // lueur intérieure du bord
        Path clip = new Path();
        clip.addRoundRect(0, 0, n, n, r, r, Path.Direction.CW);
        c.save();
        c.clipPath(clip);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5 * dp);
        p.setMaskFilter(new BlurMaskFilter(5 * dp, BlurMaskFilter.Blur.NORMAL));
        p.setShader(new LinearGradient(0, 0, n, n, new int[]{0x80FFFFFF, 0x08FFFFFF, 0x08FFFFFF, 0x4DFFFFFF}, new float[]{0, .35f, .65f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(0, 0, n, n, r, r, p);
        c.restore();
        // liseré net
        p.setMaskFilter(null);
        p.setStrokeWidth(dp);
        p.setShader(new LinearGradient(0, 0, n, n, new int[]{0xD9FFFFFF, 0x26FFFFFF, 0x1AFFFFFF, 0x80FFFFFF}, new float[]{0, .38f, .62f, 1}, Shader.TileMode.CLAMP));
        c.drawRoundRect(h, h, n - h, n - h, r, r, p);
        return glass = b;
    }

    static synchronized Bitmap card(List<Doc.Stroke> strokes, int n, float dp) {
        Bitmap out = glass(n, dp).copy(Bitmap.Config.ARGB_8888, true);
        Canvas c = new Canvas(out);
        if (strokes.isEmpty()) {
            Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
            t.setColor(0xD9FFFFFF);
            t.setTextSize(16 * dp);
            t.setTextAlign(Paint.Align.CENTER);
            c.drawText("Touche pour dessiner", n / 2f, n / 2f + 5 * dp, t);
            return out;
        }
        Path clip = new Path();
        clip.addRoundRect(0, 0, n, n, 28 * dp, 28 * dp, Path.Direction.CW);
        c.clipPath(clip);
        int layer = c.saveLayer(0, 0, n, n, null); // la gomme n'efface que l'encre, pas le verre
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        PorterDuffXfermode erase = new PorterDuffXfermode(PorterDuff.Mode.CLEAR);
        float k = n / 4000f;
        Path path = new Path();
        for (Doc.Stroke s : strokes) {
            int[] q = s.p;
            if (q.length < 2) continue;
            boolean e = s.color.equals("E");
            p.setXfermode(e ? erase : null);
            p.setColor(e ? Color.BLACK : ink(s.color));
            p.setStrokeWidth(s.w * k);
            path.rewind();
            path.moveTo(q[0] * k, q[1] * k);
            if (q.length == 2) path.lineTo(q[0] * k + .01f, q[1] * k);
            for (int i = 2; i < q.length - 2; i += 2)
                if (!s.live) path.lineTo(q[i] * k, q[i + 1] * k);
                else path.quadTo(q[i] * k, q[i + 1] * k, (q[i] + q[i + 2]) / 2f * k, (q[i + 1] + q[i + 3]) / 2f * k);
            if (q.length > 2) path.lineTo(q[q.length - 2] * k, q[q.length - 1] * k);
            c.drawPath(path, p);
        }
        c.restoreToCount(layer);
        return out;
    }

    private static int ink(String hex) {
        try { return 0xFF000000 | Integer.parseInt(hex, 16); } catch (NumberFormatException e) { return Color.WHITE; }
    }
}
