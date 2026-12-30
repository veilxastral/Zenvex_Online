import android.graphics.*;
import java.util.*;
public class Race {
    static final Object lock = new Object();
    static LinkedHashMap<Integer, Bitmap> pages = new LinkedHashMap<Integer, Bitmap>(8, .75f, true) {
        protected boolean removeEldestEntry(Map.Entry<Integer, Bitmap> e) { if (size() > 3) { e.getValue().recycle(); return true; } return false; }
    };
    static Bitmap page(int i) { Bitmap b = pages.get(i); if (b == null) { b = Bitmap.createBitmap(1024, 1024, Bitmap.Config.ARGB_8888); b.eraseColor(0xFF000000 | i * 991); pages.put(i, b); } return b; }
    public static void main(String[] a) throws Exception {
        final boolean safe = a.length > 0 && a[0].equals("safe"); final long end = System.nanoTime() + 60_000_000_000L; final long[] n = new long[2];
        Thread map = new Thread(() -> { int i = 0; while (System.nanoTime() < end) { synchronized (lock) { Bitmap.createBitmap(page(i++ % 12), 10, 10, 300, 300).recycle(); } } });
        map.start(); Random r = new Random(1);
        while (System.nanoTime() < end) {
            try {
                if (safe) synchronized (lock) { Bitmap.createBitmap(page(r.nextInt(12)), 5, 5, 700, 700).recycle(); }
                else { Bitmap p; synchronized (lock) { p = page(r.nextInt(12)); } Bitmap.createBitmap(p, 5, 5, 700, 700).recycle(); }
                n[0]++;
            } catch (RuntimeException e) { n[1]++; if (n[1] == 1) System.out.println("ilk hata: " + e); }
        }
        map.join(); System.out.println((safe ? "kilitli" : "eski") + " bitti: kesim " + n[0] + ", yakalanan hata " + n[1]);
    }
}
