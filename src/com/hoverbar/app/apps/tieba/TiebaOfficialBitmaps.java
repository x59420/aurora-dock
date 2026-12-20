package com.hoverbar.app.apps.tieba;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/** 贴吧官方位图原图（官方包 22.15.5.0 xxhdpi 73x73 WebP，首页/进吧/小卖部/消息/我的两态；
 *  23.0.1.0 同套逐字节相同、无更清晰原图，Lottie 选中蓝线框与原生实心对不上，
 *  用户 2026-12-19 定五格用官方位图原图、不锐化）。
 *  原图两态本是近黑像素；用户 2026-12-20 定实心原图改贴吧蓝紫 #4070FF（官方主色；原生选中位图本是近黑 #000212）：
 *  五格选中位图源文件与内嵌副本只换 RGB、alpha 逐像素不动（无损 WebP），形状/清晰度不变，未选中近黑不变。 */
public final class TiebaOfficialBitmaps {
    private static final String HOME_NOR =
        "UklGRhQCAABXRUJQVlA4WAoAAAAQAAAASAAASAAAQUxQSHYBAAABgFTbdt3mQRCEB8EQBCEMIgY1A4uBw0BmYAiCEAgPgiCcgVRH" +
        "Uv8dRcQEyD9+v59mzxz9B3Nb4X0LH8kb100/ip68vrkP8VZolvyIKbewMN+SaZbopNajAUnncjvtU+V9tQZlnckbTfNyfbUKTGfR" +
        "TDs6eVWPBuxuirdCMy/SM1gDC+P0SbOs0js2IOmge6GZnPTXZwPTITea5mVssArTAVoa0cloPSrM9TsBbJEZQwGI3W4ApjLnUoDi" +
        "euVKZdYVIHZyAEnmNcA63So/UQTQPrGSiZfq1ucB2EyuCn2O2eQfhU/hmtt2/SABWC8lKO5jHEBxFxQgfIwVYL9wVv5juAKwtdwJ" +
        "YPIxZK2wtIaYC7X/KJKry1E+jDtfiPJxRFa7YF4+lLhwPqFY8vL6bEN/Zo/ZXHXrswLoRKHyfZZqn8iAIp0zwH2aDSD1ChXbHG6n" +
        "1l6SKyzF8alQR+muVk2cZaDaVIcbIRLnKauM1pBtXLEUnPyjB1ZQOCB4AAAAUAUAnQEqSQBJAD6dTqFNCKQpFRYCcSzhDgAxooCY" +
        "RJjZ2ldZheJYI0H+S9lIUP7xbOAAAP77ZQYPM3X5AQ3lLUhigg7w5mQlOk+kVyhpw52FQewrMF4/WjYtj9i/83ic9chEf/eopgv1" +
        "DTKF/744W0KouQ4pgAAA";
    private static final String HOME_SEL =
        "UklGRhoBAABXRUJQVlA4TA0BAAAvSAASEK8gEEhC3h9ghgGaf4JsW7wTvASTNNV2DGoAADg2DwAAgCXbbtuGhKioF+rh7X+xLgKB" +
        "9K+I/k9A+sdf1hO46lKC5Vn5GkOkAr4PiSIn7885xKi0xOCvq7TexVde2VAnTwVsC/Eile3X7GJUesTQTi563aXRh9IvpElP15AG" +
        "or6IbHfS+2LW071mq+qPi1FmQBj1ESg2S4jeZgsx2Bz/EBTvaxyUdLdDlCndX6IMn8dmUKPUe8IoLLfmOMg3ROPwym8JGIiQNwoY" +
        "itzLQy6Vtq5IvSpo7qztt2kL0dtMIYpNF0GTcQ2wWw0BxCpVd0syFzirqaHA1ZFbpLT40Sm1lqGinWIfcvpHDwA=";
    private static final String BAR_NOR =
        "UklGRrYCAABXRUJQVlA4WAoAAAAQAAAASAAASAAAQUxQSBUCAAABkFTbVh1BT8KTgIRIQEIk4KBxEBwkDigH1Q6QEAlIeBLOgHyA" +
        "mnVPImIC5F9+dYtf3K+p34txfZbof8bvxtua3S/4Qt/sZnOF/tlN9ce4LUdYvfdr/Jw31HUezVyXoPLUhXoB2yzu5LJ4ee/PC/Ic" +
        "rtJWL31DbcgzaKU9VHq70pAnyLRRRqaGbdhGG2RsavCDHG2S0UdTdcy3OWR8AUhDAkCVCZ0BpiNKs8wgESAN8ABZ5qyAqYjbd9cj" +
        "N26SABB1M6jawYAisxpQjXZ55wHCNAf3Vd8djc7iv3d1kfcFKDKnL9xalJ4GHDPoZtxaUumpAHGYhsLTKn1d4wf5bNwbYJ38KPW7" +
        "cW/ZR4Af0PA1Hp5JRcKApZ/fCk/t8NLGAa5ZXy2xGE+trCrXCbBO0sQnuu7FeGwlqDz8AmevCuRGl7B/Ky8tB5XnJ/C3i3OuALbn" +
        "s/K+HF5eK0DqsBn96xFUeq6Nf7fS+zyCSu/c6LvQwc4cF5WBzoC/8l7rk/o94upkeAAIHcStYfXeN0WmdBWoMrAArFNsAGmEb8xN" +
        "4ACqGyEHQBnnahNkqBrAPuwEqDLYN2xjNAOYGyWpYR+hJ+0q4z8Np+vmK22SGT8NFvvozmWSOY8Ganinm3GZZNZ0ATX7J+qzcWlB" +
        "5l3qBWAlpxhiyif3xcnMmm46WpTZ3aePJZUfdKG8sbKq/KquRzkNsPpNXuW/TwBWUDggegAAANAEAJ0BKkkASQA+nU6gTQpJyFJW" +
        "LATiWcAz2QC3ay7ur35dfZL52xGRClnTct1gAP77ZQZciaEUDkprcf9vc8hKOOq80skBfAUpkwKspBjvaOpxR/oOkm9GstpZy5gP" +
        "PZfrZzQ/h1SCDY0LnTseUowJt2syW3iIkAAA";
    private static final String BAR_SEL =
        "UklGRrQBAABXRUJQVlA4TKgBAAAvSAASELcgEEhC3h9ghgGaf4JsW7wTvASTNNV2DGoAADi2DwAASbatho0EGJdLliO7kPj736uT" +
        "SMKz7klE/yeA/uVnWXSRp7Ee5nhfLelj9HD0tiJPUMPYItHEML5IqF/HzLbG4YLZexSpmH/EkIaIJQJXxCwBCqKmab+Iq5MEgRvP" +
        "KZFw8IwVweshwywaAJMxikfuQ8ozkEb4Q5z7FLE9sdQblr4cyjMTEb/RPgtUE9PbN9LnYUzp434z6kdMz0wf5cJd+iSCm9JnKXib" +
        "qX+ZZ4npsxren9T/43PcEtOXavh4Uv+Ome2lTF/y7vj8ov4dw/1KQt/yZvjWqX/H2FbSQt9rcXxf+xTdXktSpu9ZD0f3X1+7eWut" +
        "Wil5W4S6ebscI3PXBqApDWc9KkZr1wVgpbGshzkmUreNYU2lYfJf3wXg+IKXNR1XQ8StbwOAWspl1hoCNxp44plpBL0e0WQIyfmA" +
        "jUbLdtZYjeYuWxyXSUQ5zErzzyCZIp4hMsV8BcgUNc/yleIubYoJhc7jPFF0Ocd4ZnqgbNbjtjI9ldeXVQfg7UrK9N8n";
    private static final String SHOP_NOR =
        "UklGRmACAABXRUJQVlA4WAoAAAAQAAAASAAASAAAQUxQSLsBAAABkFTbet5WHwRB+CAEgiCEwRODJwYRA5uBwiAQBMEQPgiCcAZy" +
        "9NeOOoqICZA/0RrS6qfu4Qs7Fl3nCru+Vjlj37woc1tt7R1xSaDND1ntS4MuUGui7Hg2ZcEBkGXPAhCmKYDpJr6pbtbVBNn1BDgm" +
        "BQCTbV0F8FPUGt1HYlOmZIAsOxeAOEEBTLd6NNWNlSbI3idAGvIAl2zuKlDdSG50NwkAceQCiuxfgTwCEH/AG7ABbZ4/IM0Kv4I0" +
        "8Qd8gGvEgDLivA55P1SBPHIC+D41iAMHlIEAEEZ8Y64rA/XR9R/g1aUVMDciBeDSjoPWtOMft68ONYAkw1oBLNz5wteX3mjma9Yb" +
        "96oA5sYkNmCflLLRXVI6Ct3lSMen0laVmemm+1Nves1uequXucEGoqgNfJx7D9hDZuvVUx4iIsE6ihcRCdaTncx/A9XMPlHl6/Nd" +
        "zKycXr76s5hZE2RRkT3/+F2/wwnYHm5ZBHBb+Mav8E3cIjduhVTA3AYKUGRpAsjrnDVhjasAh1ukF4DJ4thgQRfoq9LqKjkbwMrk" +
        "y7hPsj7dLY+yY7QNzMue+rZFlpzs6+OZZ5/xIX9cAQBWUDggfgAAANAEAJ0BKkkASQA+nU6fTYhEKRUWAnEs4Df/wgFhHAaGEfug" +
        "IrH2krcV6DYBBrIgAP73zi/lgbIZXHuBlMfbmFhu2a1gbGsPcXKIOy30ubsldFoPkBq4vH/HhncHXWwmlmvcyxcm/RKHHkCNY4t5" +
        "6cIc0UUHMteNH8AyXAAAAA==";
    private static final String SHOP_SEL =
        "UklGRlABAABXRUJQVlA4TEQBAAAvSAASEKdAJm0TyfP/lnkYoPknyLbFO8FLNkBRGB2CNkgcu+0PIEsAkLixgFiz2iBy/8t2QWDe" +
        "+hXR/wmA/6KpHt4PilFYIzL5IWvU3QtF4zanppE3l6qxyYEkGDucGr1OIw0/cFaPp+ekqhnLFJIUPKVpzm0CadKBNs6ih6lo2oGW" +
        "lkc3S0/ULJpYDPQbApm6RRI1y5WoWkoeQQtwmgPMNJII2mDLMQhmHrZ7mKSbRoG5VQwbkBhuxKdBFphNz294AQCo8gUXAIAqX4wD" +
        "wZHq3UXk3gg+Pp4sInwV+FguFpHeHgi/4LWYlj0Hnqo7fYW76klR9uUdLhvrq7SCb7DsQ1VVWsF3VA8P1cHMMvR7Ye6iX0tn7kOV" +
        "fWL/XyU/xx3s8NiCLR44QjG4bqHIB56BDvC+whzgXyWEFIiIlYeTtAL/swI=";
    private static final String MSG_NOR =
        "UklGRrICAABXRUJQVlA4WAoAAAAQAAAASAAASAAAQUxQSBECAAABgFVrUxgHCSMBCZGAhEhAAg6Cg8QB6yB1MBKQgAQk7LYdYOZP" +
        "n/oUEQwkSY3CJhFv5PYL7r8VtMWUc04x0KMUzvqeoXMOD91/9LcCrXg4+fJWg/cHr+itrxjgBaFNZM27lJbCftUJUwhEx3gkLeX0" +
        "kcfXQQ5SGbigtNlrYBJgVmkPg4D+luOwT4QdY4MMefYy++QwAE/LAL3Lq3bLW4eJwEsYUK94atOJsSHbjlVY7IqPjVqZdGqyqr+R" +
        "4YnJ4XAJMfXbBs0oXW2AKJWNRP4VNGiI5Ra6ETGjFac4C3CfHISCwJR+RSWlpgldlJTx+ZJB8MCJpFM0OzSaLpIZcuXmNVQQFEpU" +
        "hNyxoGqgdWCcU6sTCzcALV+KVNfitMQqKQNuy2N3kGJMpb9VyXZy21revkwrU+jmJvxXmSu2VcT0FfWlsLsQVZm90roMz7lMzmlU" +
        "pfVqVnxWvKt8ZNSEbdXGzmUIcu8tJSGpQt9WugwlwTun1FAnIPmmTy8ZvTkMJYG6WkeW882UaSvs0Kwwq0+/T+SxZshzsnUDTav6" +
        "03w83HbJWDwJM2+jbAzplukN8QYaetxiYgLKq663nUkwP0/vAfUM81qxjXTjSq+v0/8wvssPuPVZ4ajLsmJt4VUYGA/OBbGqmXOv" +
        "8DbHZ34b0ODdSUjXzdyYS8nxNaXonoXPo8nyH/jZj23y5/cHDnhy/1twAFZQOCB6AAAAsAQAnQEqSQBJAD6dTKBNAhSaiwE4lnAM" +
        "/cAt2su7+ZqefTSZwKP4XO1HSgUFQAD++2UG2uCQNlqXHl0TXTxupojvHlu1Zt9sxfAIGjf91NseXrL2TU0qZaMBlrjGAbGx9ngU" +
        "rFt9hdHqrxBOUTpVSpm3VmGp5IAAAAA=";
    private static final String MSG_SEL =
        "UklGRn4BAABXRUJQVlA4THEBAAAvSAASEKdAJm0TyfV/bx4GaP4Jsm3xTvASTNJU2zGowYhj9wAAkGTbSiBJH9NErTCyFdn/ZjOz" +
        "ROhRjSL6PwH4a00PLq21wplC5Z+pv12j5RhUlxpKT+5SV/PxdEV16cmR/GTR052cVHUoyQN19VnO0VSv9RRN9VsPdfVcj1T1/TyQ" +
        "1flKZiTedJhV9c9GSQMK2fQIWkyShpwmHEOzxQhyGZAGFYMcRWmvhXnu3WHK3gjTYkyx6B4G3zsMtBAdQFm/WRkAVgQGgHR/WY1g" +
        "1PbuvfYGJL56v5jwsep+2Wt7Wj5sVjV87rGB/tAOvdTysZcsVPhXVJeawlAsVKU/H2+J+1LbYXHZfBTRg8UiHzibLDBDTJi2EGxD" +
        "K4DAuARgK0x3AvOHu2SH4qzh5O3qhbPD0aRD9HIzCccvLwkOi48Jl2l6+OcDYDnXvAA8T2U/QGrzhMA55XKNMWWO3hvfv2Jv26nJ" +
        "l4bwxKKqI+O/SInwxxUA";
    private static final String ME_NOR =
        "UklGRpICAABXRUJQVlA4WAoAAAAQAAAASAAASAAAQUxQSPYBAAABkJRtc9hGA0EQBoIhCIIZrBisGFgMWgYKAy8DQTCEgSAI32Fc" +
        "R1L21FNETID8ug5byqWUvMePCns1nl5f8UPiV+d9q7pebIyuulaoPDbrT+BYae/c95ajitdY2g+YLnNw3/YgzzXZDeRFKrctyshk" +
        "NxxLXHiLMjp3x7FAxbcg49Ucx7QDX2RqOB1/JiV8kdkv13WKmisyvwG0KRXglAWDAeQJG4DpCrK5HsY1l2TNAlCGbQCnLBoM6GFU" +
        "deq2i6aP/vZ+vCMZIA8KHWjiDWhPEsD+TuhAG7QDJBfxT16uviMFQMdUoMtC0eUxF/BvJelAHRIA8lIvwIZEF2+2RTJAGLG7cBM6" +
        "cD1JLr23Ox2RndzvxqVP5Bu+5f3NxREF6D+IqLwZggzUKfZgyTn9/5AB1orDktOldqcjNrcvVZyMDK4sdQLXELmAtlQH6phvgLBQ" +
        "BEhjossLVadjpANtHQVoMrgAxGUOl0apu1ZRA0yGvwDyIhUgjdMOdF0iAZhMLAAWFlBzaUYwgDZPDaDK1K0D1FlqAKZzJDuaTlED" +
        "6Cqzi8N0wt7xSeYXB8eoULlNsmK5wdKIcHR8T7Jm7g6sbm/Er86tbbKq2g1gZ46bqm4pn50fzyALZ7sbarusrS8b1EuQ5TVdA9ou" +
        "H6rpvB5YTUE+e4te5Rc2VlA4IHYAAAAwBQCdASpJAEkAPp1KoEyRxFMBLBYCcSzhGETrABBP4DY6byGrfmgO0crTrv7Xzn7vAAD+" +
        "+2UIiBWM2id7Q/681lXoHVQgfraqNAdGfK9s5uM9pRW3+wsCJa8+srJS1MCQlxqT/6aeI5L+Y0SKt3VqosAAAAAA";
    private static final String ME_SEL =
        "UklGRqABAABXRUJQVlA4TJMBAAAvSAASEK8gEEhC3h9ghgGaf4JsW7wTvASTNNV2DGoAADg2DwAAgGTbTtjmI3ApJiUGof0v1qkQ" +
        "ckcdRfR/AvDvOsRcaq3lSI8KR2PRjld6SHpNWedG/lIX60a+QpOdp6djyl4mN6fsL06aeDxdDPF5Omji9dx2it+vTVkcT9pC7En6" +
        "lia+y4Yozmew696kmkVxP4NVU4yIxKqfEKqJFKMwFQQgaRoAXCbd6JDfO+6afMsmQjbtEcVmPKKZBHkEmyTNcCTB4tDMACBq2q0Z" +
        "kUXRyEWIrJECfItxsqgqEZbFOeUxfv+28ndkF5VSXyGL6OEFIMwFWAYPBABv3TDB2Fdx77pm87Nt4E6izzZpVw8f2gLZYG6ZFR9J" +
        "9B3G1WhM4asEfCReyFZkwgR1GKJnmL8tMtRhyGK2o2mQVIllkbGxGlRF6rKcdwRem/lDLF3WG7bGuSQizCymTHtQLKwnYXd1k7G/" +
        "OsnwWD3MDJ9lbuMIr8SbrgDHhTfwAd/0ZqNZA9xTHgb9wEMpX0PBLQc8O6Y74R82AA==";

    private static final String[] DATA = {
        HOME_NOR, HOME_SEL, BAR_NOR, BAR_SEL, SHOP_NOR, SHOP_SEL,
        MSG_NOR, MSG_SEL, ME_NOR, ME_SEL
    };
    private static final Bitmap[] CACHE = new Bitmap[DATA.length];

    public static void draw(Canvas c, Paint p, float k, int index, boolean filled) {
        // 解码出的位图像素原样画（选中态源图已是贴吧紫），笔刷色不再改写任何像素。
        int i = index * 2 + (filled ? 1 : 0);
        Bitmap bmp = CACHE[i];
        if (bmp == null) {
            byte[] raw = Base64.decode(DATA[i], Base64.DEFAULT);
            bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (bmp == null) return;
            CACHE[i] = bmp;
        }
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (p != null) bp.setAlpha(p.getAlpha());
        // 73 画布含原图留白，整幅映射到 24 网格，与换前描摹（73 等比映射）同视觉大小
        float box = 24f * k;
        c.drawBitmap(bmp, null, new RectF(0f, 0f, box, box), bp);
    }

    private TiebaOfficialBitmaps() {
    }
}
