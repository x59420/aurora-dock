package com.hoverbar.app.apps.dewu;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/** 得物官方位图原图（官方包 6.6.5 四格：得物/购买/探索/我；
 *  每格未选中白线框一张、选中深色白实心与浅色黑实心各一张，126/127x96 WebP，
 *  选中带红 #FF4657 / 青 #00DBDB 错位边）。
 *  真机原生四格是服务端下发皮肤、包内这套是兜底图（细节与下发版略有出入），
 *  用户 2026-12-19 定就按官方位图换上、不走运行时抓取。
 *  深浅按系统夜间模式选选中版；未选中包里只有白线框，浅色下把白像素转近黑
 *  （原生浅色就是黑线框），深色下原样白线框。选中两版像素原样直画不重染。 */
public final class DewuOfficialBitmaps {
    private static final String DEWU_NOR =
        "UklGRmABAABXRUJQVlA4TFQBAAAvfsAXEKdgIG2b+De97Tcx//NvIG3b0GvgSxtwGQAgDAAAjx5gCACQJEmO2zSHEIbDDSTY//8s" +
        "RcD2ANZJERH9nwB8I58SHV+ruDM6P8VZpPvkbPNH8ZVIZnO73YK/BLev7y6J5Apk1hogqgIhFyDz7JCSq05kGpF5aeHQlmhm8Zat" +
        "cHt6b8gsDm15zEwoDP+GSV7kPiDzFNnJIHNzEsn1VvtOIeSCG7CRAvs04vxwaOHcE8hDQmHo0iGFsUu1n1bU2rE3P9oXqR56k1lr" +
        "H1bU0pncBRBV6Ud5IA2P3ZDiSM4DMIiIvMh96EFmrQHKR/uAopbO5C6AqKpOZBoRNQJBFe0qD6ThUcgFxc0aQwjyC2MIIbTNSF72" +
        "fvsBvUja/WgVxsziKkhmYaMgR0mWKmB+WtEYiAy3v90Wl98csrndGrDRv/gK/hKcm7dTvEEPT9cs+DYO";
    private static final String DEWU_SEL_DARK =
        "UklGRkACAABXRUJQVlA4TDQCAAAvfcAXEMfBKJIkRbVMZlbHvs6/CmYGEQgh2cpm8BFSjTCFDHqf4DOKJElRHoOqi/udfyPMMAxi" +
        "2wZ0NKCBBiLKpsE28BrsbyABvGvC/l5HPtM+LPUYbC6oZezeH+oSJSSBIySBd/obfELSd29slVfeVJ1RnVGdUdOTa0LTk2tC05M6" +
        "o3/+3TCKKSTrkjYFCOQUFwpKECQuTtJugcpAoJweAyS4tt22kd933JjeaClUvqWv72Qa09v+t8aI8oAU0oGI/k/A6GfvvzdX/v5p" +
        "SgmPX06N2T1K5Jf3/n5OiW+dGmMOkvh37b1/pOSfjTHbixR+e+/9NL2xMcbsp3AXUAaDvW/TmJknRNy/CiquiCzzkshxlSUAsGTR" +
        "XwOFWlsB1YQUaiMng9EppIjPR+mco6B10evBeN0CQtEaIdICugpEWkBF1gOiRA44I1IoUQEwkeSkEZFJsJZoDAYA2KD328g2HWKj" +
        "dTCo7qLoN1fvt9Sk1d4yKBt/KxUbHBSL/vqGmtTxArSrgOvzYehbAEyRb58Jx9eAVEHFzNwAjcucRX8NFJ3ypqHSRa+ApgxK55yr" +
        "gbqk0pVEE+dsnnoWAFOkA84o/u3RiIgU/4VFRCbZKtcAWvf6aiNWAdQuRIZoqYjfAFlFbH7IapzbAFmN0IyUzJOALMc6il0y24As" +
        "d57bjCT9DdrvYJreODhM4eLKe/+Y3rMxZuckhdEf7/3DLLWtU2PM/ijNy1vvHx6nKY2fT8327vHoZ28=";
    private static final String DEWU_SEL_LIGHT =
        "UklGRuwDAABXRUJQVlA4WAoAAAAQAAAAfQAAXwAAQUxQSEYAAAABQBXJSohABCIQwSa+KDYjihGIQID3fh0jYgLs7b2qR2ElyR6Z" +
        "myKujnYGjFAwHCXn++8DAUrA4K3jBoNBB4wzS0LXsrc3VlA4IIADAABwFwCdASp+AGAAPok6mEelI6KhM1npsKARCUAapLUZANsB" +
        "4gGSAegB0q/lFarZ48/seob+W/XvJ+fffyg9ZtxB/WMkR+d945/K98T+6bBL2Tz/Wjj6WQbTgPHb8MB0ClG1q39miBklFRQh4JiL" +
        "WUYn9Ozm8Qt0Y4AKmiKUBKHTk5e1b1OZDGYXjdP2t+Ou/A1hivfTYO/R2l4TjlYGy/Lmbs3D6njqOy15ZxfqOBFgw9OyLFy5NF4r" +
        "7W5pO7Sup+gJcZJAAP78XSv18zuLD9pjyd1mZY5c2RkmRkWRDyhnc6FB4E+RjaSRes4GvYQOCoVPpLq8CJ8z2iviDQ30MYXyZ0x1" +
        "mEYJ/zxxai4WBpkm7pTYNQnhx/+1rnfwPR/+3XH+A/+8wt0WSmDoLMiLvc07vXKPW3xnZQDX15k+SoFMzpHDrQP8K1jgMA2iKLtK" +
        "V7VlkuxG8A4q63K935C0GJcuM3Y6Y5tTcID8TuaxfHDt/E7meOT11LD/41yX6fEfiF3pJPCKb4TTKKg/8Bp/bGgtkIE0d5zP3g+D" +
        "K/4uPq5f+KAfsQgO6ZSGGEsPObZDU+8S8J11Bz1Bcu+LhnFEabTnUbMbiH4QvU1XjIlLTzGD/i7ev/MtrgwaVy1WYXmOYMz0/oif" +
        "xpcywmep76XgZpy5PgQ7wobVGfMVW25/G/U5dAgEHyVeI9XSw3bIxgBhok8JOS5fiqohn/+LYX39f9QnzRbFXINc73p8M9yre8R7" +
        "BEbcyAgxHsoNCMnoF6ZissYGt567poG2OTjubZenx3DpwA/Rm81fHJTd7z5c1bt3B2D6HST++cFj4EGhzd+/vlpK2DpvDgUtRdXw" +
        "4mt+fOH3LVKnbUcvcO2iIrwbwd1LuIfB8Dd/g+BRHW6n6eXiUsgGRvkDTIg2WSmXpxb6QAHS/rore52RY8/bVmwxEcFvsmrqjleC" +
        "aoaiGH4+IebakmJxxXw6Pgx9rNqbkWfGdhaGEOP+9Iclx6K1mFldI0hnkWw5jcyQJmYMYGgxXJuzFo+0AgBgL0/NwDeM69c4CtQy" +
        "qM4TKJ7OCT0M/ihEEGICcPw8AXsVQys+zm97Gp8FDCf8Quw7WKXAlCrkbaoaJzjU8papMb1U/jUGrHI9HV/v1shNK3pBlTpy0CgO" +
        "4iPQ2bhaJIGQrSE37MZlsF0BEN6CCrQuh50x5iCXt68YB4AAAA==";
    private static final String BUY_NOR =
        "UklGRuoBAABXRUJQVlA4TN4BAAAvfcAXELcgFkzmL90Xw/zPP0G2Ld4JXoJJmmo7BjUAABzbBwCALMl26zaiIGoYRS+HAs/+9wrH" +
        "0hig/1IV0f8JSH8c53l/1FrXOXcor40X2y59kcrlXTry1bhz7sY3vzat9Wy/8N2Jb57WWdLTsegTvrtQsJrTy0UNuQdqziFdlNPo" +
        "EF8B0CFdHk6AJT41km6UBrSQ/ikutQQx4jbHsPnZY3h0rgK6vL0CNY6a3r7GcQI/73cAGoMCe8casL3fBrQYAJb3WwAC+3rU10tc" +
        "YsqllcvrpWIkKuFGiSqb6UoGzvriCeQrkxnDyHfk9GK+I5vcuSmCYuT9xJTPbzHD+w1mDiO9XzJL57YIDkA9KLB/fhWoHk7gp2MV" +
        "qB17AGcECuz3fc33HYBGt8IaHcByS0lyApySplsWgKgE0FV5qqsCEtRg5kupcrmmy7MZ/Ikp10Sf6DjqE5VrxYi/8aYkR6NtkpIc" +
        "jbZJiiqbfENKaUi/DunWbHJk/zuKyYweRlP8FSMeJIi5c4tJLs3y6W1A89GA3d8BqA+N4QGcHatA9VGB+umdwI+PA1B/Cuwda8Dm" +
        "YwOaP4DFxwLw4YkpPoqRzy6bycdkxhCyj2xyCJ4nb6VzozfxlhZfS/KfF8c5/RUK";
    private static final String BUY_SEL_DARK =
        "UklGRuYCAABXRUJQVlA4TNkCAAAvfsAXEP/CNrKtKodfBloBof335jyMfPe24SqSbSdqDPAQkIMD/Gt69/4Rd1lFkuxkXvgiGngI" +
        "wL8oFLwE3J5D2ratahL0I7gRxHCNM+gZfAyK4OxLUAD++wsCAl4wQEBAwAABAQUGCBigQFRVGUYhClFKVqMUpShEIVmNUhSSYRSi" +
        "U52TyXwDRxFm0MwX8wf8zWN+NmkpwhdUFeN/3EPj5l2//1+hOqrQFPRQr9AcVWhCdTRHEyojBTEPQowUPIUHNAm/IsS4O4A72SKh" +
        "pffzHk/tvri7w92ernK429Meiz1c7nK4y2l8uZc5XdPiT/Pst9IEgGjbdiGp0tXm2Lbe2LZtz///Rl6KN8l4rYj+O3AbSZFcu8eM" +
        "tf0E5z91qsu5jCuESKQyxSrzVOUSwjfpomGXyIvgJKtMOtUVoZI3b3WzuXw+m054F7PWRL7a8aSUUZeCGdKC5aod31TUl6JsgqJg" +
        "xeC3IqXcowncsG9vtavp3sWJzHPZJwXl1S2HST74AXXLjMEdbm5srE0JTGpaiWhgGut0Y2NjY1YI1NJFRMPgffYKI3hvAmufCWtr" +
        "lgjrQFqztyY2DbUrrQI1slGoHWnF3upZN9S2tGSyrSgeH3zzFFIt64XalBZDun33z+Wbpjak+ZCuAnw8WIlgw/g/WovrlPqRTtjU" +
        "1007EQ0gHbEXO4pSs/Aly+JapHG0dahmIiJ4x7OkSDULXbIs5Vp1d6l6DKmBjYEth3WvtJsH8XajPIBoLU/PjifuLt+vnnweQFh1" +
        "rAcupkQqmeiSZXM1bAQ40GFzsYnS8tAzFawuqQ/njM1gdRJRP7pkWV2HNIRzziax2oloAN3xsNqkQQ3GeeiZGnqeZks61qy9jY2N" +
        "NZMdeMFHevhxHnymhp2n2VK0locd55lsS6VBzcKO87SA7XgWoEHLw3a8zwD0hpZjo+Xm1ekWfvOmEz1OPZZZKOPy3C0z7fw3iAMA";
    private static final String BUY_SEL_LIGHT =
        "UklGRioDAABXRUJQVlA4WAoAAAAQAAAAfQAAXwAAQUxQSBUBAAABgFVbT+YKCUiIhJGAhErAwcXB4KB1QB1MHUQCEiIBCXnof/Ml" +
        "b3etiJiA9M9xaeNg5nMrDpXz0hfXIF+I9e1Bjvwt/WRzY9enS5jneqK7E7s+5Ebp4Vblge4uVL2Xkl6ucqfFA7mbOb1J804yvqqq" +
        "Kjm9naeqascnd5Q+SEtVF5rMS20PsnWoeTaVFSBZ2pwrCErcTgiqpepcQ9AsdQQ9blcEI26M4OYcOzctCQKJmyJczql32Q5hoKgV" +
        "DJtzxbmTnYqhRq1j6FG7YLjYuWIYdg7nGANHbWIQO+Lcck5BBi2jICvk3OZcQVFidkJRrVTnGopmpaPoMbuiGDFjFDfn2LlpRZw7" +
        "UAwrJBiErCSqHWDL6R9QAFZQOCDuAQAA0BAAnQEqfgBgAD6ZPJdIJrAioTC8yhiwEwlAGpeRmfdsD0/+g//pboDms9RZ/lv+39gD" +
        "9M+tSyK2mKbE+FdJeAX1K7yKhWcSjS+5vw9oibSWFsn/WT42DfoO1CFvu6u6xRhF2A+fuStGqzsOLACMDBAvj6MF/0NgAT1eysnA" +
        "gIm7T16FBZU7oTypLrEC5PAA/vrXmjwQb/5gAgOf++VPv///WXx7Hk38s15NMg+bL7SKkIo/rRXCxFwZCO9jhYEukdfmGOjqwfz/" +
        "GF21xcj1HVkf/4xf86El6oxEMQuyZPa19qmlsFPMDkvUpXQ4Vizg667WckM206nyD7MkjofrUN05/2SzG3OzP/gyOO+hLXBg+dSF" +
        "Fn/JAyhVCpl3v9WyUoajnmyR5me+AzeQKwXDcc4ZdSYqLxHHfoo/n4BMEP1oOyNyoyr/ICSQnM3xyt40Mwl6TMvOYvtAW4w4U2OV" +
        "MhTINuhSvQfgrmDEjUoAx9lu2vX+H+yLbOkXg4W70jIS1LwQsiBRXmfuys8wYA2gu2KOduO4BNM9BBLv+PeUXf94g89GWXEHMjXm" +
        "6t5sR9N4SQq1e03P92LFlOKrblw6RwdnVBQoDX0MZmYwdj5Qrx7I+xoE/jiNL9nbQJktmEa+fX6/viulCU2IWnrRAAA=";
    private static final String EXPLORE_NOR =
        "UklGRkQDAABXRUJQVlA4TDgDAAAvfcAXELcgFkzmL90Xw/zPP0G2Ld4JXoJJmmo7BjUAABzbBwAAdNt6wVgo02mV6SW8/7PORITo" +
        "z7tWRP8dyrYSN5AMiGZDKov9AvV/Gc1+3RnqFyHfl9seBfYqtYsQ3VOuPxsJR2AewMU6hKsz+qJ1fEf/xZjyUxhH3Cd5q0llWJ8I" +
        "XezLS4vXLFPwUDFees175nGl7g0DK47agBgxgr6semwF25kZnpiEdbOt1otPryagx4c1Ri90ot7CuufbMG5ZCcz3sYTyNfCn0dTI" +
        "No6Vfvn4qTz1xVrN0CFj+9w53BWP1hp5L9rDl/Ag/t30Xb/o+DeLCZplUZSN6KksrnWyyTLeCT30Umr74DeTpGytvUmrSoa5Mhhi" +
        "xgRJZMsc0MARtaZof3DIUmD7k4GG0pSqyxeCLOWvFeEHduQH6luIYgAE5V1YuB/UfmxpJ82LBTKj7+wpQ2Z220b5TrRt1AiJA69U" +
        "sZ3BD7RkO42tvyMaSai5V8mebY6xDDYRtaI9VgosWh5FqQpdYzlLuSbGA7VFIwY/95W7Lt7PtVVsMWKQeyMLmsSZKiNcm+SVUQ4+" +
        "8kFNd8J8neorttLEFOuACqX42enepuRBBt/NNeqZcFUKpIcI5pqtW5a90Z9ohl+zfOIGYhk+iqT/RE+oEm7ZAj4Ddu2y/QisiLQ4" +
        "7N2cIJwS/sEVKrj2wsuMrXW6g7CpYjzaqAakZYA6ZteTMlK0kY0o1I5Oy20O5XPFk77ICVODA/KZXE2GTgGE+2Ojun0eB7YzZVE4" +
        "bTRtBqcnFYzL0Z8y2bU9E7GJH/t98YqXJ6LCXjWQmTv73pnkOJn7Ej498KsWeDyzeJkIKp88aaS/sy+JZYBTp3yV6qbKTK5fcjJH" +
        "ogsmjMXkRZS3pNf30xCisjUbQREqhSVYbtpXg5LFptJ771brjEukx4V0TY4/ND+GBi1flWUgT8LoLW15fOGjfCVj4UAxSh51YN83" +
        "WP2MyrzZUx+y1RP8DKy0LbC5w//wgHk7Mpm1H7aSAcBpxvxr0GpR3IG/E3dSPm7lnVjzoS0v4V3IG/0maenSzIwd2NUZYK893qhn" +
        "oGsEXT/zJNxcoP51EHaj/i2jAg==";
    private static final String EXPLORE_SEL_DARK =
        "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";
    private static final String EXPLORE_SEL_LIGHT =
        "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";
    private static final String MINE_NOR =
        "UklGRqwDAABXRUJQVlA4TJ8DAAAvfcAXEK8gFkzmL90Xw/zPP0G2Ld4JXoJJmmo7BjUAABybBwAAUJBsK24lPZ5w8TEWNnqc/S8W" +
        "NBhUPXdERP8nQP732Kmq/p58zFbp1u0Tl9+J87ly2rL/Tbhn5WILen/uWfmixbv7qezXz5pCCCGtpe6AhTvTwm6JKoeXuPXg5W7L" +
        "G92anFyo7x6mN/VDtyYnF+u7Q/W39KRbVL6o1sCvG3rS1ihfTh1+3c6T1lS+7muDvxlPayoDqjVVb0WtMZUh1QDM3ckGYCqDagV4" +
        "3cgToKoM6xv8bWhtggwcG3N3kQGyDF0A0k0ogOlY2lR3D7kJMngCSLegACajuwpUdwe5CcNJAoh3YIDJ+K4pN+AB1gmkALj51kZn" +
        "8E2cbwM2mdFVIE/nANYppAB1Ot885ogAOltsdA7fPGZ7A1Xm1CbOVoAyiVRgnW2byYA8mwF5lgKUv2GWEELwbqqtcUsI4bEM5nOl" +
        "X4EySwVqpVuzH8cXTtox1W+oHnKcNR3kyXl3yEyvU9sOLafgOUTmQn8kgOlVahCOhAvIA7zolrioLmHrxCMbYHqNGlCO5E4Jqupj" +
        "6ZC/FmjNy25qygFHa3qFGq07YE2UXW8N8Vulw5YfPfkAuD3tYHpOja7uLQCr9H02uuVb1gOKdkITT2F6Ro2+28uN72hhf/vWegDT" +
        "xlUg70ntsbljavRN9jfApFXjYP6WswNsjRQgHFh32NwRZ+zmA28gdoyDpt8SfZfPupaG1OjbkhzUusPm9tzGbtUD+rZV2idtWddS" +
        "ViejxqY6uTDssbmdjf0gF6o1SUZfAV5XSLBeDbIba68GuTIDZBneVQB/hWjaat2Sk4O6btQtOblSAUzHk9SYXjG2WpNkQmcAtszl" +
        "DcBkyqXSZp3HvejqHBI6YAZYCeP8bAaY0Q8ya+jt+1E8J4PMquVMGCWeyTrJT+WsjuLPUOMUL3btk1Nac/Yy7CPnNaVcrAfPCV50" +
        "S3QysQbr8BruSWsPmT5YQxxMaTcfHt7N5JbwCNagY5VOv4RT7lWCnnHxk/XUo3C0DKWcND3mDGDL0asTcerDywA2d2wpnNSR/Blq" +
        "OLIYl5se+amc9SO5U1B8T598NWvPF867kSR1Slh8+HTAPq+Uja9vn/T6VPolLMvj3UkydjKKl663zvH0WMuhuq0+9Q6bl64WapSJ" +
        "9X3GvLSLDymlGB4qrbczReU2w3akJidXRztSvNzqEssGVlYvX/VrMap9opf/HgcA";
    private static final String MINE_SEL_DARK =
        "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";
    private static final String MINE_SEL_LIGHT =
        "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" +
        "YAAA";

    private static final String[] NOR = {DEWU_NOR, BUY_NOR, EXPLORE_NOR, MINE_NOR};
    private static final String[] SEL_DARK = {DEWU_SEL_DARK, BUY_SEL_DARK, EXPLORE_SEL_DARK, MINE_SEL_DARK};
    private static final String[] SEL_LIGHT = {DEWU_SEL_LIGHT, BUY_SEL_LIGHT, EXPLORE_SEL_LIGHT, MINE_SEL_LIGHT};
    // [格][0 未选中深 / 1 未选中浅 / 2 选中深 / 3 选中浅]
    private static final Bitmap[][] CACHE = new Bitmap[4][4];

    public static boolean isNight() {
        return (Resources.getSystem().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    public static void draw(Canvas c, Paint p, float k, int index, boolean filled) {
        boolean night = isNight();
        int slot = (filled ? 2 : 0) + (night ? 0 : 1);
        Bitmap bmp = CACHE[index][slot];
        if (bmp == null) {
            String data = filled ? (night ? SEL_DARK[index] : SEL_LIGHT[index]) : NOR[index];
            byte[] raw = Base64.decode(data, Base64.DEFAULT);
            bmp = BitmapFactory.decodeByteArray(raw, 0, raw.length);
            if (bmp == null) return;
            if (!filled && !night) bmp = blacken(bmp);
            CACHE[index][slot] = bmp;
        }
        Paint bp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (p != null) bp.setAlpha(p.getAlpha());
        // 原图画布 126x96：高映射到 24 网格、宽等比居中（透明边距溢出网格不裁墨迹），
        // 四格墨迹同高、宽窄照原生（探索/我天生偏宽），两态同画布重叠对齐不跳
        float h = 24f * k;
        float w = h * bmp.getWidth() / bmp.getHeight();
        float left = (24f * k - w) / 2f;
        c.drawBitmap(bmp, null, new RectF(left, 0f, left + w, h), bp);
    }

    /** 未选中白线框转近黑（只改 RGB、保留 alpha 边）：浅色原生线框色。 */
    private static Bitmap blacken(Bitmap src) {
        Bitmap out = src.copy(Bitmap.Config.ARGB_8888, true);
        if (out == null) return src;
        int w = out.getWidth(), h = out.getHeight();
        int[] px = new int[w * h];
        out.getPixels(px, 0, w, 0, 0, w, h);
        for (int i = 0; i < px.length; i++) {
            int a = px[i] >>> 24;
            if (a != 0) px[i] = (a << 24) | 0x14151A;
        }
        out.setPixels(px, 0, w, 0, 0, w, h);
        return out;
    }

    private DewuOfficialBitmaps() {
    }
}
