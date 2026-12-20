package com.hoverbar.app.apps.pdd;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/** 拼多多官方位图原图（官方包 8.36.0 r/e0/e1、e6/e7、eW/eX、e4/e5 WebP，
 *  包内无真矢量两态、全字体全量核查过；用户 2026-12-19 定四格换官方位图）。
 *  两态原图原色直画（未选中灰 #666666、选中红 #E02E24），不重染。
 *  中间点我领券是服务端活动格，不在此列（运行时抓原生，见 PddIconPick）。 */
public final class PddOfficialBitmaps {
    private static final String HOME_NOR =
        "UklGRngBAABXRUJQVlA4TGsBAAAvRAAREDVAjGS7beNSFXyv/xqMDxj43zn+F4EQANrcIIMQspjDQbIZTBqjmMIcuI2kSFmm" +
        "arrpuTf027lQakZnRt2lIEY3LUzXoa9bLl2FbNtq6oKmrLMt1zA8ZqnJhkccBVxARgXg7Aa0ziYXlOiTC9bBpMqv07aX1nT9" +
        "3vUmW38/L1n6Psg68liP5J+t/+FvJcmk+oLj9KSYlM+LzVIJJvVTRrKcbfLA4mG1EmueZzI/TBQaRPI4QDllyih9hskciztZ" +
        "OetS+3k/NZlvkWx1y0SLPT2t6dvPugzjVrnCqM5UzquO4sSWK5HjY9uodIa3HbmgkgsW9HcVUFa7YTGIOCyNKqFY3bSwXQca" +
        "G1G7w2xYBhmRz2ZIFcg2NeXTNipCXoZNbLkI9dJh2VZ/XUDJjRajRm7qdTRDWAmMMPV/rpioxBYeoKPuBezTKsMLShYoD58v" +
        "iE2qeOm5hVew0/QvkJkqmL7g4b2YpQEA";
    private static final String HOME_SEL =
        "UklGRjQBAABXRUJQVlA4TCgBAAAvRAAREBrIjWRFshya1X/zpgdo6u9rIZ7woKV3guM7YcHjIBBI/C17EoJs2xDMtt8sACb/" +
        "CIYwi5mkkk4aKUSRQHcTwNfx3nmOuGSKniWwS/jMvvA3zxxFEg88s04HlNo9eBSMMjzyjJ0IzTz6zNP85uEpJTfxxD2v7slX" +
        "yacu33G0XNrwXW3mMc331hz08P1lP/Ese92nds90lT3K8mytpWvDMz5mqmmet6ZRz15SiAP2GlO7Q44SVoaD2gxp5rCHPmvm" +
        "yLpVzLHnRnfw8dAcXkkKXie58IzkwPNK2gtQvrcsUekHWC98rAKlfD4NRxg6YawGsaMIwydKi6CB1JgBwtj1gdRiUTJ+Y6wX" +
        "gKTgLZINT0lS0BY3O9YqW1TDOaQycKpgzsoXFA==";
    private static final String VIDEO_NOR =
        "UklGRlABAABXRUJQVlA4TEMBAAAvRMARENXIbSA2kqRs/80/gf7F3b3HokkwAjEAEmULoB9hEAASiSiyiCebhKJIYoknQP+I" +
        "X/1yL7nJLUeyl8dvcbCRHMgbEvCR9KVAXkpg6tgTeNOFBUwd/AuvA9apBXSMptFgrzxRBh06fhhYHZSBhUosA6udMrDSEWtd" +
        "T8DW1oBc1+tSTWTOOpXIzRMJYHN8A8iDArpUYjVQew6tUht8z2CJWWA7AahcIDYFLaih/iuKXCGvDCzFTbazhAEN4CFNE6CX" +
        "NK0J4CFMNQ2wlKbhALOEqa4GSGmqDlDitBpcXDiQ0tIAC1k1AWaopHAAS713mDQAD5W0GmCW3j6GA/TSBweYbC310QHWxkOF" +
        "abmXPj3CkP/pBCAIiI0aLDELTHcdWkyD7xXQJaIaqD1NAJvjG0DqcSI39WxNIbP0aq3xS/9YAQA=";
    private static final String VIDEO_SEL =
        "UklGRkoBAABXRUJQVlA4TD0BAAAvR8ARENXAcW29UbYj4v5XB5P8+Y/VJ/mrSK4GsOTyTj0l6SsEAom/zg1IJm3jX3CznQYB" +
        "INEIJIAMElliiCHGWGKNEZ4A/WFvgwVTl4/9jLVaWMvEIs+Csz6sQA7LCixY62YOxcLSlauAWxdzKA8NfSUDtUsFJg1/Amq7" +
        "CkwqMQPL6jYHIKvMZRJYqpoSMKvUBMz7ZiBpoDY+ulcgPR6PRwLqo/tofWRHpOcu5oh1a2WOYLc2B0QfWhjCrSlLy01JWmo6" +
        "SDv8w6ujjocYuO4+XF7aozqLmxt0rLFQzSUWaodYqE4eC9UUDZ2jYdHQaEyxGEscLNF3aLkQhdEZMCQ7MGgAh4ZcEFZs5+EM" +
        "HQB11PHA8CGE+g8pSUtNWVpuMmnWpAdZB21pLsmtjZrLcdOO2WV41h5tfAQ/mv6AAQA=";
    private static final String CHAT_NOR =
        "UklGRkgCAABXRUJQVlA4TDsCAAAvRAAREAXsSHbDNm72rv8aAgIEAU2+IxACYJozBBFEDCFM4yRBZBHFOKYwBpKkNOIyycUT" +
        "0xN+7388TOB4UGmtlYKsA8wNolmlr4di6WF7J3EaDGfO3GQTVM8BlGn8HSbFd7wEhqVGyHBSrPQdUK5Zx3gncACEoI0KHoGB" +
        "V+5hBZ9+HA0PoyemGcgU/7WO+CriM/tEBSzPGPhbXoRIPV2J+8wMLerhAlOtD7RPU/Wj6keqGgYGPK/BM5wZV4pSU0pOCtkr" +
        "lJu3OWfgwlNae/MdjPenU7OcwDFD94id8u/kAjdYVG0Dd/pcWJqYUdYO0VprM8sPm6VHJVYX+XgjVSWCtUNpTWdtZ4/YrKyS" +
        "9pqyyo1zcWA1kjG4WK/kHAivm5LkL7nbJP6pCBc1U2nwtDQ7E5EKCk2XcDoIT0OttdHKRVBlFCx7zMag/kCeLhDTukIc3b/X" +
        "cvURmvjwtPZeP/RHVD7iaLuRp2T9SLp9J/HNvS6o6ARzZ7iqqT7QLTu5W6a3BwiwOlQVcRtFXcBFa6ccvuk1bU0tTiTKTmF/" +
        "SgNiAvKJyRV7xcFfGLrvEfNDvDLhbHSMxrTHex+90iVSKibhXdpcDuQuZPrSVK9mZ701c4sd7VYNtrtYo0azFvSXjXCweVLe" +
        "sVI3+slnUHzW8yD0WD5ttPst72Up7UTF3HYUoEM39B2ln9bRtL4dne0F4HgqgaEe19gasnxAUzTgs1D3NzoeG7FJmXXtGKC3" +
        "5QKMzc0frWDU6Nf3mn4PAA==";
    private static final String CHAT_SEL =
        "UklGRrwBAABXRUJQVlA4TLABAAAvRAAREB7IDejWbQbKp/vPZ9mmxfT+uIMAXXQQOAGhNQQNoYsWEMDzwcMFAimEuQ1CkgLw" +
        "CE+QQAZBxJFEHFGEkEMUETQB+Bdfxh9cn0ldnL7pp/isPs2H+/Jhm10yg/xdmt+3/sE0piVfrVPbWLGomD9pfUXxnRd/2kQf" +
        "q9NjLPmhZh6pPCIeb1cy7R7zVCL91h73VJrusRelGB5/IhDnOG5l57nvFCam18S59kvV2Hi7kpzvvFCdczvrrOaJGiuvIXHe" +
        "I1SYlUB17vkg7OSQ2KVDYWcA1PkvIP+ABuwfsAEhsTHsbI50ZmMYiVBlYFmoAxghq0A1ikE0AaCHGoAaSgCQ4imHGdoAWqgc" +
        "Zjw+APFwqVgl5AMQJ9okbuYXzS+aOakAjSbyDdQfkAEYPwUw2RUAGOz6IbPbBxi3FejMJoKN2Q6psTINQVgNnGrhtM6wGXVc" +
        "LWxML202G9cLk4SbwsPWncbCMn7Bxm3hILifGAzcrx69bRDO6KyBUDz2WUFZIjMBrcXVF4h7TD2DXEcxK2nsqqqatyQjsrEQ" +
        "tWZJdsPSaAqOdcvoaabUh2TFzwc=";
    private static final String MINE_NOR =
        "UklGRvIBAABXRUJQVlA4TOYBAAAvRAAREDW4cSMpkF5bZPv//JgZGhhdTEcgBoBGAPfNYRqjyGMuWWQTRw7HMACQNDi7AB3h" +
        "Ce8/hjEQYULf+H6PYATH3ABjOv4yPAwPz0epRWhAY86VcEKVII4dA2w/lkMkIYPPFADKPPveCiHDxBcEDpwBDfNzy7ohTKdw" +
        "E76HQ2kLuVjA39tac2JGuV0emU76NpZk6STuAKeNJ4msHG07tW43TgzZjXjsGlv+xlCNN3scf2OEjYjOmR2ek/U+uOo92YkV" +
        "VLh3OHhNLqCTnOMB2xSUgCYeZ2BNMSpXzG03msbUDCF3ZC6xcZ3DO+AyQyG/lqEENOTXMlph8L1b4IJufP5uru4kLus3q3n2" +
        "us7iKKUOoOM0GUqzqQ3V45Mmw7jTk1Ay1G4jkTpeHMlpktFwHTX5x8WBZApB8VtgOkaMj41coRNL6VsyxlVc0kQjAO13FEA8" +
        "ZBDBPxAjBWupZaiBC9AOTztkDeRKUESiMtMq8hCiHh410YbICwEYJL2EjrwQPizXtUte/G5XZdArf/yLghlmEXQQNBHUQxg2" +
        "EctNFEQPVdVEaTZR3z0MiSYmTQ/jqomZ18Pg7GH6NjHCe7gDPRyTHi5SD2eth9vYw4Ft4UpfdepxdupbPC+0eOjo8OTS4vGn" +
        "eXg=";
    private static final String MINE_SEL =
        "UklGRvoBAABXRUJQVlA4TO4BAAAvRAAREIegoG0bxqVU/tB2aCho24bx+PMciE+QbdPD3B9xaty2cbYk13u/993/gZvaEM3D" +
        "VAcf84ONLJsvzjxaFJ7qOWjMhP3fgizZduM2IkANFOe7/+VGliCi+z+i/xPAfzHEuG0xBj9hXqWp3Ooo+YjrxVRV3rdrW2ov" +
        "Ktb1WGZW+bSdS8Qin7f9u6SyoObwTSyyaNu+2IYs2w+7vcvCelpNlbWTzd5l9dNi67K8znehicO+vcrisoUXhzi9noXhRbdH" +
        "WdzWJ5v6keNBFsftV1RPMn9c4rr8GL403uziPN1c3upN86YBiGpRZrYpM1vIBKZY7pAsMgS1SEAySUB6l4EplhnIJnoA6U0G" +
        "9m7SgGIiegDl2QiwdzHtQLUR3SE9KxC72CrQjDKQnzUgGUmAYZOBXZ9JApJRtCrA3uWlnkAyayY77F1e6wlBTQJUkyvMLoaa" +
        "wiGWChQTUTFWMR3AZbN2AU5/Gdj9JSB0dxtA8Tb4m7zlm6jO5g3F1wh3p6+L+zA8afxB8pT5HYYf3R5w+Ll4XLyM8GzrTiYv" +
        "Dx8Xr7OHGt6Fsl6LGIa62oiYxrrW2DAOZaUWMQ/XOiXy5dHX0MTHsazQdr6f7aueWDKc7YuRAsvOojZazsDS8czjTS8p4jHO" +
        "lEuptZScjo1/Pg==";
    private static final String[] DATA = {HOME_NOR, HOME_SEL, VIDEO_NOR, VIDEO_SEL,
        CHAT_NOR, CHAT_SEL, MINE_NOR, MINE_SEL};
    private static final Bitmap[] CACHE = new Bitmap[8];

    private PddOfficialBitmaps() {}

    /** index: 0首页 1多多视频 2聊天 3个人中心；filled=选中态。 */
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
        // 69px 画布墨迹约 66px，映射到 24 网格墨迹约 20.7，与换前描摹同视觉大小
        float box = 21.6f * k;
        float scale = Math.min(box / bmp.getWidth(), box / bmp.getHeight());
        float dw = bmp.getWidth() * scale, dh = bmp.getHeight() * scale;
        float left = (24f * k - dw) / 2f, top = (24f * k - dh) / 2f;
        c.drawBitmap(bmp, null, new RectF(left, top, left + dw, top + dh), bp);
    }
}
