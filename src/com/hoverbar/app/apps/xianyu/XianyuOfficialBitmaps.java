package com.hoverbar.app.apps.xianyu;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/** 闲鱼官方位图原图（官方包 7.29.52.2 drawable-xhdpi ic_tabbar_* 84x84 PNG，
 *  包内无真矢量；用户 2026-12-19 定中间卖闲置不换、其它四格换官方位图）。
 *  两态原图原色直画（近黑描边+选中黄），不重染。 */
public final class XianyuOfficialBitmaps {
    private static final String HOME_NOR =
        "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";
    private static final String HOME_SEL =
        "iVBORw0KGgoAAAANSUhEUgAAAFQAAABUCAMAAAArteDzAAAC/VBMVEUhISEiIiIgICAgICAgICAhISEgICAgICAfHx8hISEgICAh" +
        "ISEgICAkJCQgICBAQEAgICAfHx8gICAgICAgICAhISEiIiIfHx8iIiIgICAgICAkJCQgICAhISEgICAfHx8gICAgICAfHx8hISEf" +
        "Hx8gICAgICAhISEfHx8gICAjIyMgICAkJCQhISEhISEgICAfHx8fHx8fHx8jIyMgICAgICAhISEmJiYkJCQfHx8fHx8fHx8gICAh" +
        "ISEfHx8gICAnJydVVVUpKSkfHx8gICAfHx85OTkgICAhISEgICAmJiYkJCQfHx8zMzMfHx8hISEfHx8gICAfHx8fHx8gICAhISEg" +
        "ICAgICAiIiIgICAjIyMtLS0fHx8rKysfHx8gICAzMzMgICAfHx8iIiIfHx8gICAfHx8gICAfHx8gICAgICAfHx+AgIAgICAkJCQg" +
        "ICAhISEhISEgICAgICAgICAgICAAAAArKysgICAgICAkJCQgICAjIyP///8fHx9KRRpNSBk+Ohs4NRxvZxSIfRG5qQrPvQfr1gPI" +
        "twiZjQ9pYRVQSxlrYxWhlA7dygX24AKcjw5nYBYtKx6sngz44gJLRhp4bxPjzwQvLR2/rwm4qArz3gI3NBw8ORvn0wRbVReomg3B" +
        "sQlDPxvaxwbs1wP54wFFQRpLRhmBdxJUThg5NhzgzQXAsAmQhBBhWhfhzgWxogvWxAZiWxZkXRb65AHx3AJZUxhEQBrRvwfSwAfb" +
        "yAUnJh6woQuyowsiIR81Mh0oJx4zMR385gEfHx+FehGGexH95wE8ORzw2wMhIB/Nuwc7OBxMRxn75QFHQxqUiA/+6AGViQ9cVhcj" +
        "Ih8xLx3l0QSilQ3/6QHizgWEehLVwwbu2QM6NxypmwzjzwVVTxhaVBfYxQbbyAYnJh/q1gReVxeRhRD34QJZUxdCPhtWUBjNvAiW" +
        "ig8qKB7/6QArKR6ilQ4gHx80Mh11bBTp1QS6qgp2bRRSTRnfzAUsKh4wLh3k0ATx3APHtghlXhbG0OiQAAAAf3RSTlMfNEi34GTH" +
        "MJNdfkYQDtkEv9N/n+iFHoJL19YHzmuhxcbp9S9SpcEn7d8z+TI9Npn85sxCprBNGxz+OZpuVVGAGgMZtHjbCfiVrhQVegpJLvSR" +
        "nP25Vm9QLboWEd0S7IkFcSkmik+92nsYecQC8SrQbU5nj/BoAAy+nSN3LAHeEz3zJQAABEtJREFUWMPtmHlYFkUcxymtPDJLkbSU" +
        "DC+UQyBBRM1AwIMQ5fVWyIOkYCUEU0Feb+2k8qLAA1EEwQNFEcUjYkujUClIMiVLCglw8MDI88nnN7v7gDuz785g//Tw/XM+8/2w" +
        "78vuzjtjNu8/iFmTtElqIjHTnTubm3d2nh7zqKQ+CxeJSqYu9HkEUouoYWKDDIuyaKTUJ/IhJWgjRzZCanx3rkjM3AgjrzQsVKQm" +
        "dAaXVAixURTX6qqramurquuuKUM2ngK7tP8CpV8Wl4Ok5MSVKcOzXmOVvhkod/P//gPVS+2NfJkEzmGSugcp13NxH3oov1xU4BuC" +
        "fmnAJLl15WwJUqXk6hWZjw3QK/VTnqDffkLE3KlQnrCJ+qQTrKRC0Q8liJLCM0XSpNFz9EjHG6Tp33+HNFJ1QZpmCDcpFcbIH+zP" +
        "u0gz3/4oz4wUtKW+zvLMbwqRiZz4Wp47wltLKgyVpuUeQzpy9Ig0faigIY2UJn15GOnKoevyN0CXRkhTsu8gnfl1q1SJoEk9pHvp" +
        "YBbSnbuVuGPlQZEOx/z+AcSQA/txazhZ6jsbaMFlxJTLBVCb7UuUjsOvzkuIMZfwS3YwUToQWCZiTiYU+xKlXsD2skuPQtGLJHXF" +
        "X/jP7NIM3OxPkLoAKUYcuQ1VF4L0dSB7eKR7oBpCkPYDUs4j3Q3VfgSpE5BdPNJdUHUiSB2B7OSR7oSqo1rq7gDkPI/0PFQd3FVS" +
        "D3xf5FGvprqa+inycPdtlXQmXpJpvXsP3sdH7tEoXrJnqqR+MJ5Oq8Fbo4BG06Hsp5Law/hpWg1W5CIaPQ1le5XUDsbTaDX8rdFo" +
        "GlA7ldQNxuv4pHVA3VRSWxhP5ZOmAu2jksbAeAqfNAVojEoaDeMn+aQngUarpAEwfotPegtogEoqGDSfKE0pfqIMgvqFYg0kmUea" +
        "DNCa8JYKBrKNR7oNYDBB2hNIEo80CWBPgrQHkFIeaSnAHgRpkOZyoiktBxhEkA4CEscjjQM4iCDtDiSR0oONXhkFJkL1VYK0G5BN" +
        "lB7scSoocBNUuxGk84EcP0W5azaK4kbK/XbqOFTnk35Lvay5nG5ISNhAQf9A0Zz4A60rsHj2xTQeii8RpZbAzrFLz0HRkijtov3y" +
        "owf/n7oQpXg9FRNYnTfFhmtpw43ECwC/2MzmrC2GWifK7iQc/8n1GSzOz/E+QgynSL2nYl6zZZ1e5fa1a3CntzdtxzdK3sHmrv7s" +
        "5u+fmvB9Eh/7cY3c6Ejfmz7f4Ozpq48+3PHB3vdz3qv3lJVkZaxaGbtieWV6fv2pHTQ2vEZ/8tFWzbKl2alLFv91obiIyNsbNQ8R" +
        "3hogMmdAO1PHHW7vsDqfszN9huLefZKB4SqfHddW37lUm9Yh/gt6O5jQOYZatuo4hfFUclr0Ky09W4x48pnA+vrRzZ2a+Q954vEw" +
        "70aeSRufdo0Os33sqV5mk19sOudvkv5fpP8CYthISuvrJR8AAAAASUVORK5CYII=";
    private static final String CITY_NOR =
        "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";
    private static final String CITY_SEL =
        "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";
    private static final String MSG_NOR =
        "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";
    private static final String MSG_SEL =
        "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";
    private static final String MINE_NOR =
        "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" +
        "QmCC";
    private static final String MINE_SEL =
        "iVBORw0KGgoAAAANSUhEUgAAAFQAAABUCAMAAAArteDzAAACslBMVEUfHx8gICAgICAgICAgICAkJCQfHx8gICAfHx8fHx8zMzMf" +
        "Hx8oKCgfHx8gICAfHx8fHx8fHx8fHx8fHx8fHx8zMzMfHx8gICAfHx8kJCQgICAgICAiIiIgICAgICAgICAgICBAQEAhISEfHx8f" +
        "Hx8iIiIgICAgICAgICAfHx8gICAfHx8fHx8gICCAgIAhISEgICAhISEjIyMgICAgICAmJiYrKysgICAfHx8gICAgICAAAAAfHx8g" +
        "ICAgICAgICAfHx8fHx8hISEpKSkgICAgICAgICAiIiIjIyMgICAfHx8iIiInJycgICAgICAgICD///8iIiIgICAgICAgICAfHx8g" +
        "ICAgICAfHx8gICAgICAhISEfHx8fHx8gICAkJCSsngz85gEuLB7GtQlGQhpCPhu5qQp2bRRsZBV2bRNUThg7OBzWxAaqnAx3bhM9" +
        "Ohvx3AKViQ9jXBZqYhX34QK7qwqUiA+xoguomg2ShhDJuAi3qAp4bxOWig97chMxLx2OgxDGtQh5cBNmXxY4NRzbyAYnJh/54wFS" +
        "TRnNuwc/Oxutnwzx3ANlXhbhzgWklg1WUBhLRhmilQ26qgrjzwW3qAvr1gNBPRsmJR/k0ARyaRQhIB8jIh/XxAbPvQdaVBdwaBTi" +
        "zgXVwwaEehIpKB41MhzRvwe1pgvq1gQlJB+ThxDOvAfSwAfm0gSyowtMRxknJh5xaBQ0Mh3o1AQiIR9hWhewoQtDPxt0axSMgRH/" +
        "6QAqKB724AJ8chOwoQyjlg3ItwhAPBsoJx41Mh3cyQWKfxHt2ANHQxr75QGIfRH/6QGLgBH65AHv2gPjzwTMuwhVTxjBsQmpmwwf" +
        "Hx/44gL+6AGHfBHw2wMkIx+Thw+AdhJbVRe0pQvn0wQ6Nxzu2QN6cRNrYxXy3QIuLB0gHx88ORxbgxy2AAAAYHRSTlPkyp+1YBUx" +
        "id3MBfQTk6+sxe78nP0KesLtB1CxHmjJj/AEdZT1U6hHEOvSy2qyAn33XizYqSIGht7plwBixtlYUlEfGfpPsEwz3+wPIdA3+QEt" +
        "X+B/+4EgSa1nTv6rgByBvT9bAAAD6klEQVRYw+2Z6V9MURjH02JJIrsSQkkYZCKMCWWZsqRQg2Tf9yX7vmTJLkoqkiWlbKWO0ELI" +
        "aJtRtlTo/5Dz3DvNvXNn5t47h1fzvHzO+X0/957z3Oc857lWY/+BWVmgFqgRC/YOGaWcrgicuSAgUD4uYvZ4H3OhQTKP0Wq2+Y6Z" +
        "P1I0NDhcOkzNbQN7e4uCSvy81MZsyFTh0AEj1KZscpgwaGSEmof17+smAOreR0eaVlFdVV72UVX6ruR1wasXWb91xnr15Avt0a9Z" +
        "9Ty3chtiWl1O9lPtePdwflDPblpJYRWbCPbkzUN6SufBfKD+2k1vzPyEDNmDG9pVGGoa6u9LL2WeBhmzjAqaOtcU1JN+zuJ0ZMru" +
        "0w87zzi0B72eWbXItN2lVrbjFKNQet8bNIiP3bkN0516GoG6U8z3iKfV/gBBBzeD0Egq5hsQb0spAklXg9D21Hpq+EPRd+qLnWgA" +
        "OoDa91okxPJA5cgNlUBeSksXxESlyUCdwQn1g8E8JNASE7DOhQsaDGHfqBEKRdewcMEsDmg4PGimYCaKj8PKdhxQKR65+kk4FN2C" +
        "c8teDxoEZ1yVCCa6ch1rJ+lBZZCTt4mBomws7qQHhbfPFcVEmVAPsKHBUDNUioPWQFRNY0G9IfDFvT1CF7DcjwUNwd7zIpnoK5Yv" +
        "ZEFHYW+1WOg5LJeyoErxAfXXCrC8DQs6HXvLxULPYnlrFlSBvWVioXXwTbGggdj7USxUheUBLOhM7FWJhSLIRmSh7zif1MzXj4Fq" +
        "jexGxWN5KNmQSsJyL3OC//LFl/lMz2mo1834TGObcvKpJwzXByxvxZlQKvgwT+IjqZ7h+4blMtGp78FjPPWEri8ayr+WPJN0RvLR" +
        "Iym6jnKqJDus6zwEESVhHycenMdJbWqTMyFXu4AxB6k7xAFG9O3HPiXPg28fIIr2xt7M/5my59Fxqtb8vJvx9r+w05XnEb3LwLVs" +
        "J2PWDvhIHQwVE4XMYuJYHBcyIYpZor1l1X2myp5Lv/SZRwuYc7aD25l/gXbvDJt5pIaVS59ht1wipJTM2Np8a1Rf36KXHzbDiK3A" +
        "onfTnvoTG1PjirM2rNdPjusg8BX2BMvzkrWgmkDwIqFaAxobklee1aBo60PwcvaFEgznc41cxWsFVCup6dbkLrwl1HqqW3QhdjVP" +
        "pPZdLbcj1URQRdEdD6swQu2O0hXL6VnyMDKNmeicZdopg+xItJCil9YvaR637iKy2XUeml2La+KTFr1JPq4z1Ha4oLZcez5tORsf" +
        "4g1ExQTirU65rRvhpmyAo7PEnPaxVK993F3p6kCs0T3HKdTLpZWspcTy88AC/d/QP+MM6ayHN2jNAAAAAElFTkSuQmCC";
    private static final String[] DATA = {HOME_NOR, HOME_SEL, CITY_NOR, CITY_SEL,
        MSG_NOR, MSG_SEL, MINE_NOR, MINE_SEL};
    private static final Bitmap[] CACHE = new Bitmap[8];

    private XianyuOfficialBitmaps() {}

    /** index: 0闲鱼 1同城 2消息 3我的；filled=选中态。 */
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
        // 84px 画布墨迹约 68px，映射到 24 网格墨迹约 18.7，与换前描摹同视觉大小
        c.drawBitmap(bmp, null, new RectF(0.45f * k, 0.45f * k, 23.55f * k, 23.55f * k), bp);
    }
}
