package com.aurora.dock.apps.tieba;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/** 贴吧官方位图原图（官方包 22.15.5.0 xxhdpi 73x73 WebP，首页/进吧/小卖部/消息/我的两态；
 *  23.0.1.0 同套逐字节相同、无更清晰原图，Lottie 选中蓝线框与原生实心对不上，
 *  用户 2026-12-19 定五格用官方位图原图、不锐化）。
 *  原图两态都是近黑像素，用户 2026-12-19 定原图是什么就是什么：两态近黑直画，不再重染成选中蓝。 */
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
        "UklGRogBAABXRUJQVlA4WAoAAAAQAAAASAAASAAAQUxQSPoAAAABgFZtb93GEAxBEALBEMJgZtAwiBm0DFIGhWAIgfBBEIRv10SW" +
        "dv8VEROQ/vGX6wPYeyvB8qr8GDVSAY9DosiD59cc4qK0RPU3dVpv4itfOVAXTwUcC/EineOv2cVF6RF1nOz0usmgJ6VfyJCZriED" +
        "RH0R2e5B781spnvNVt0fm1FmQBjNESg2LcRscwtRbe7/EBTHNQ5KOjshypLOtyj187gZ9Cj9nDAKy6k1DvIJ0Tjc8yEBAxFyoICh" +
        "yK28yaXT1hWpewfNnY39Nt1CzDZLiGIzRdBk3ANsVjWAWKXuriVzgbOeBgpc3fOIlJofXdJoqR3jFFvN6R89VlA4IGgAAAAwBQCd" +
        "ASpJAEkAPp1OnU0EZCk1FgJxLOAZuABbtZdaJMZazcjhOuTlWSU8TeeqN+iHgAD++2UE4IzNX16W/6bH7d5H6j+8cvC4QYYhEk6z" +
        "e98bseyF2xetSqB1PsuUNEA4NaZQIyAAAA==";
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
        "UklGRiYCAABXRUJQVlA4WAoAAAAQAAAASAAASAAAQUxQSJYBAAABkFXbbh1JgiAIghAIghAGHQZtBjGDFAOHQZqBIBiCIQjCnUdV" +
        "bCt/Mz8RMQH0Lz/Loos8jfUwx/tqSR+jh6O3FXmCGsYWiSaG8UVCfTtmtjUOF8zeo0jF/COGNEQsEbgiZglQEDVN+0ZcnSQI3HhO" +
        "iYSDZ6wIXg8ZZtEAmIxRPHIfUp6BNMIf4tyniO2Jpf6FpS+H8sxExG+0zwLVxPT2jfR5GFP6uP9l1I+Ynpk+yoW/pU8iuCl9loK3" +
        "mfqXeZaYPqvh/Un9Xz7HLTHdVMPHk/p3zGwvZbrJu+Pzi/p3DPcrCd3lzXDXqX/H2FbSQve1OO7XPkW315KU6T7r4ej+6Wt/eWut" +
        "Wil5W4S6ebscI3PXBqApDWc9KkZr1wVgpbGshzkmUreNYU2lYfJP3wXguMHLmo6rIeLWtwFALeUyaw2BGw088cw0gl6PaDKE5HzA" +
        "RqNlO2usRnOXLY7LJKIcZqX5Z5BMEc8QmWK+AmSKmmf5SnGXNsWEQudxnii6nGM8Mz1QNutxW5meyuvLqgPwdiVl+u8TVlA4IGoA" +
        "AADQBACdASpJAEkAPp1OoU2FFCkAFgJxLOAaAwBbtZd0YK49IW3ziuIc59L9TXzjQAD++2UHGU9rFBPl8qs8Jzg8Y3Iu4kTtFIsR" +
        "7lxixZ++PdTumlMXqZS5QLxkNa48GhIk3yaJiv3CsAAA";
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
        "UklGRsIBAABXRUJQVlA4WAoAAAAQAAAASAAASAAAQUxQSDEBAAABkBQAbNxIgiAIghAIhlAIZjBmEDNoGbgMAkEQDEEQDEGzV2RJ" +
        "e78iYgLgv2iq3ftBMQprRCY/ZI16eqFo3OE0NHJzqRqbHEiCscNTo9dtpOEX7prx9LmpasayhSQFbxmas20gTbrQxlm0m4qmXWgZ" +
        "ebRZZqJh0cRioN8QyDQtkmhYXomqpeQRtACn6WCmlUTQBi3HItjZbdcyyTStAnurGBqQGC7Et0EO2E3vO3wAAFS5wQUAoMqN1REc" +
        "qV5TRK5G8MPHm0WEXwV+WF4sInM8EH7BH8V0nDnwqXrSLTxVnxTlPL6HR2P9VkbB72A5l6qqjILfo9o9VBczy9L7wjxFb8tknkuV" +
        "fWL/XyU/jytY92jBDg9coRhcWyjygXegDt6vMB38q4SQAhGx8nKSUeB/VgBWUDggagAAADAEAJ0BKkkASQA+nU6iTYSUKQAWAnEs" +
        "4BmpAH0Xqzb8GeOwWJB4/yMpgAD+985BhdAhL81OPhZy7ZrUkQRhNwIm6cfuEaLJZUCsE+/rBO6TIibfGP3v1CFMZ6LPiqAUTQYZ" +
        "vUJQfmsXAAA=";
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
        "UklGRvABAABXRUJQVlA4WAoAAAAQAAAASAAASAAAQUxQSF4BAAABkFXbbh1JF4IgGEJBMISCIAhmYDPoMHAY1DAwBEMQBENQvy1L" +
        "89VfETEB+GtNDy6ttcKZQuW3qb9do+UYVJcaSk/uUlfz8XRFdenJkfxk0dOdnFR1KMkDdfVZztFUr/UUTfVbD3X1XI9U9f08kNX5" +
        "SmYk3nSYVfXPRkkDCtn0CFpMkoacJhxDs8UIchmQBhWDHEVpr4V57t1hyt4I02JMsegeBt87DLQQHUBZv1kZAFYEBoB0/7Aawajt" +
        "3XvtC5D46v1iwrdV98te29PyzWZVw+ceG+gb7dBLLR97yUKFf0V1qSkMxUJV+vPxJXFfajssLptvRfRgscgHziYLzBATpi0E29AK" +
        "IDAuAdgK053A/OEu2aE4azh5u3rh7HA06RC93EzC8ctLgsPiY8Jlmh7++QBYzjUvAM9T2Q+Q2jwhcE65XGNMmaP3xvev2Nt2avJD" +
        "Q3hiUdWR8V+kRPjjClZQOCBsAAAAEAUAnQEqSQBJAD6dTp1NCIjIUtQsBOJZwDP3ALdrLsG4uXVOfFnFHW6X/AV+xBbAAAD++2UG" +
        "2uCQNlvj/TSjMwMnOdHtm9kk0wDyQ+2YXGyWfNPFxJ28PqvqfSjcMXW4D9QSmUtKc1TGIAAA";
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
        "UklGRgoCAABXRUJQVlA4WAoAAAAQAAAASAAASAAAQUxQSIABAAABgJRtTyDnl4CESEACEsZBcVAcDA62DlgHIwEJSIgEJOQw2xAy" +
        "PfUUEROAf9ch5lJrLUd6VDgai3a80kPSa8o6N/KXulg38hWa7Dw9HVP2Mrk5ZX9x0sTj6WKIz9NBE6/ntlP8fm3K4njSFmJP0rc0" +
        "8V02RHE+g133JtUsivsZrJpiRCRW/YRQTaQYhakgAEnTAOAy6UaH/N5x1+RbNhGyaY8oNuMRzSTII9gkaYYjCRaHZgYAUdNuzYgs" +
        "ikYuQmSNFOBbjJNFVYmwLM4pj/H7t5W/I7uolPoKWUQPLwBhLsAyeCAAeOuGCca+invXNZufbQN3En22Sbt6+NAWyAZzy6z4SKLv" +
        "MK5GYwpfJeAj8UK2IhMmqMMQPcP8bZGhDkMWsx1Ng6RKLIuMjdWgKlKX5bwj8NrMH2Lpst6wNc4lEWFmMWXag2JhPQm7q5uM/dVJ" +
        "hsfqYWb4LHMbR3gl3nQFOC68gQ/4pjcbzRrgnvIw6AceSvkaCm454Nkx3Qn/sAFWUDggZAAAAPAEAJ0BKkkASQA+nU6dTQkJSFJW" +
        "LATiWcAz6AC3ay6ySTkMRriY5wGSWRpB7jyA8gD++2UGquCLB44GzUoX2/aIvBxIWwXK//Z4GvWazp/50c6lJ8b/uB2DjoqWem6A" +
        "AAAAAAA=";

    private static final String[] DATA = {
        HOME_NOR, HOME_SEL, BAR_NOR, BAR_SEL, SHOP_NOR, SHOP_SEL,
        MSG_NOR, MSG_SEL, ME_NOR, ME_SEL
    };
    private static final Bitmap[] CACHE = new Bitmap[DATA.length];

    public static void draw(Canvas c, Paint p, float k, int index, boolean filled) {
        // 原图原色不重染（用户 2026-12-19 定「原图是什么就是什么」）：
        // 解码出的官方位图像素原样画，笔刷色不再改写任何像素。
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
