package com.hoverbar.app.apps.tencentpioneer;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/** 腾讯先锋官方位图原图（官方包 7.10.0 app_home_icon_*，五格 96-108px；
 *  全查无底栏真矢量，用户 2026-12-19 定五格换官方位图）。社群选中用点击 APNG 末帧
 *  （绿气泡带笑嘴，名义 selected 黑手柄是旧遗留对不上），末帧墨迹比未选中大约 16%，
 *  用户定「原生就是会大一些」按原生大小不缩放对齐。原图原色直画、不重染。 */
public final class TencentPioneerOfficialBitmaps {
    private static final String HOME_NOR =
        "iVBORw0KGgoAAAANSUhEUgAAAGEAAABhCAYAAADGBs+jAAAEg0lEQVR4nO2dS04jSRCG//SjNrnAbFzbSvMwSFgCsYAV6j7BdJ+g" +
        "u08wPSdo+gQzcwPPCegLIHMDI7GDsoo1KwtRGwTkLEx5Sj0z2JXOrIq041taZEbInzMjCBsDMAzDMAzDMAzDMAzDkERUnUBRkiSJ" +
        "np6eokajMVZKXVadjw28kTAajU6FEL8CaOUfF0L0AXxXSt1WkJYVyEtIkiTSWp8B2H/jx8YvLy9fNjc3f5STlV1qVSfwFq8CBnhb" +
        "AAC0arXa2c3Nzan7rOxDVkJOQDTvmnq9/s1HESSvoyRJWlrrIQoIyKO1/nF/f//l4OBgbDUxR5CT8CpgnitoFpdCiI8+FGxSEiwK" +
        "yLgVQrynLoJMTXAgAAAirfXg+vra5p7WISHBkYCMqNFoDEej0VcHe1uhcgmOBUwRQvxOtXOqtCaUJSCPEOIPpdRvZcWbh8okVCEg" +
        "B6nOqRIJFQvIINM5lV4TiAgACHVOpUogJCAjajQagyRJPlWZRGkSCArIaGmt+1V2TqVIICxgSpXDP+eF2QcBeaoY/jk/CT4JAAAh" +
        "xIe1tbVhkiRRWTGdSojjuA+PBOSItNaDskQ4kxDHcb9Wq1XadSxIpLUexnH8wXUgJxKWQEBGq1arnbke/lmXsEQCprge/lntjpZR" +
        "QB5Xwz9rEpZdQA7rwz8rElZIQIbV4d/CNWEFBQCWh38LSVhRARnW3jY1lrDiAqbY6JyMJIxGo1MW8A+LDv8KF+bXjycmpgGXmefn" +
        "5/dbW1sXRdeZnIRvBmtWgnq9bvTcFJagtd43CbQi7A+Hw1bRRSYnYd9gzarQCsNwreiiyj/8xbAEErAEArAEArAEArAEArAEArAE" +
        "AjSqTiBPmqa4urpyHqfdbqPT6TiPMy9kJKRpivPzc6Rp6jxWkkzmj1REkLmOHh4eShGQcXd3V1qsWZCRsL6+jmazWVq8MAxLizUL" +
        "MhKCIEC32y0llpQSSqlSYs0DGQkA0O12SzkNvV7PeYwikJIQBAEODw+dxmi326ROAUBMAgAopdBut53tf3x87GxvU8hJAIC9vT0n" +
        "+yqlIKV0svcikJQQhqH1K0NKSa4WZJCUAEyKp80ivbOzQ/IUAIQlSCmttaxSSmxvb1vZywVkJQCTltXGq5fqNZRBWkIQBDg6Olpo" +
        "D6UUuZb0Z0hLACZFepGWlfopADyQAJi3rLauM9d4ISEMw8KF1WZhd40XEoDiLWuv1/PiFAAeSSgyZaU2JZ2FNxKA+V/dJycnJWRj" +
        "D68kAJjZsiql0Gq1yknGEt5JmNWy+tCS/ox3EoD/H0f7VIzzeClBSvmv3x3+6zFfMJEwtp2ECd1ud3r3N5tNkm/WzIvJHw4OtNbv" +
        "HORiRJqmCIKg1E9qvEWn0yn8nJqchAuDNc6QUpIRoLXum6wzkfAniFxJ1Hh8fPxusq6wBKXUWAjx0STYMqO1Pt3d3b01WWvUHSml" +
        "LoQQBwCMgi4ZY631142NDaNTAFj4qp04jj/X6/VfMPmS12jR/XxBCHEJ4GI8Hv/ly//uYRiGYRiGYRiGYRiGYfzjb0Dbm916O6VM" +
        "AAAAAElFTkSuQmCC";
    private static final String HOME_SEL =
        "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" +
        "gg==";
    private static final String GAME_NOR =
        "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";
    private static final String GAME_SEL =
        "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" +
        "AABJRU5ErkJggg==";
    private static final String PLUS_NOR =
        "iVBORw0KGgoAAAANSUhEUgAAAGwAAABsCAYAAACPZlfNAAAIfklEQVR4nO2dQWwbxxWG/zfUEklkqHQAO6ijQqOVBCjWIeyhlW+l" +
        "Djm7gBFfTZ0DVNIllwSwhOaUHiwbSK+mLz0kLZCgxxYQe4uQg5mDVAM2qTEqp40MFBvBagpSnOlBS3YlcrnL5S5nKc0HELDJ3Z0f" +
        "+vHevp2ZnSGMGPPz87zRaBSUUpyIpgDklFIcQM7z8eK0PkTkABBKqedEVGGMiadPn1aGozweSLeAXnDOc2NjY3kp5U0iyiul8ug0" +
        "ZGCIqKyUqhDR35rNZlkI4cTdRlykzjDOeY4xViSim0qpgg4NRFQG8MiyrPKTJ0+EDg1+pMKwNJjkR8u8arVa0iwFgGbDXKNWAKwi" +
        "gVQXM4KIypZlbeiMOi2Gcc45Y+wugKKO9geFiEq6jBuqYW5E3cOIGnUWHcYNxbARS3394gDYrNVqG8NoLHHDZmdnC1LKhwB40m1p" +
        "RjDGlp89e1ZOspHEDHOj6i5OouoisVmr1daSungihrlFxRbOf1T5IbLZ7FIS9zYW9wVnZmbuMMYe4+KaBQC8Xq8/tm17Ne4Lx2qY" +
        "bdt3lVIlnL/CIgo5APds274b50VjSYnnrVyPGyIqNZvNtTj6KAc2zDVrC0B+0GudcypSyqVBTRsoJRqz+iLPGNvinOcGuUhkw4xZ" +
        "kRjYtEiGGbMGYiDTIhnmFhj5KOcaAAD5TCZzL8qJfRvmlqnFKI0Z/o9Sqhil5O+rSrRtewXAZr+NGPwhomK1Wn0U+viwB7rdTY9h" +
        "Horjxslmsz8P240VOiW6RUYuoiiDP7l6vR66CAllmG3b93Cx+waTpjUCH0hgSnTHs7YG12QIgjG2FDSeFhhh7uCjYQhIKR8Gpcae" +
        "hrllJ49Rk6E3nDG22usA35RoqkJtOFLKab9OYt8Ic2+CuYREGfzJ9eoF6RphbnTtJafJEEQ2m53u9mzWNcLClpiG5Gg0Gl096Igw" +
        "E13pQUp5+ey9rCPCTHSlh24VY0eE2ba9hxEt5RcWL+H9lbcw/c5reGMig53tI5Q++Q5i90fd0qLSUTGeirCZmZkiRtSswq3LWP+D" +
        "jYXFcbwxkQEALCyO43d/nkPh1pua1UUmxxgrer84mxLvDE9LfFydzOL2b97y/b348U8x7po4ahDRTe//24ZxznnaXqYLy/XFcVyZ" +
        "zPr+Pj6RwS/fmxiiovhQShW83VVtwzKZTEGHoDi4+ra/WS2uhDgmrXjTojcljmQ6vAh40yIDTmZBjWo6vAh40yIDRjsdXhTGxsby" +
        "gGuYia70I6X8NeAaRkTvalVjCKTlkYmwEcFdBQhsbm4ur1eKISS5+fl5zqSUXLcSQzgajUaBtULNkH6UUpy5S9cZRgAimmKMsSnd" +
        "QgzhkFJeHlNK5XQLaTE+kcEv3vsJrr5t9XXe9RuXQh1zu089By/q2N0+wsF+vc8zk4GIpigtA5aFW5ex/PG19lhWWni5X8fnDw5Q" +
        "/tO/dUsBAMGQgqls/Prr+ODTn6XOLAC4MpnFB59OYiFEFA+BXCoMK350TbeEQN7vMUA6RHKxr4QThYUb47olBMLfeU23BAAJLF0U" +
        "hf8cNnVLCCQtUwxSYdje7n91SwhkZ/tItwQAJ4Y5ukV88eB73RICKf32O90SAMBJhWE726/w2Yf7ONhv6JbSwdGhxO8//AfE31Mx" +
        "t9Eh27YfIyVrblyZzGJh8VKkB+eFxd6Fy872EXa/ftXXdQ9eNPDNX37AUXrusZUxIhJp6QB+uV9Heb//B9TbQKBhu1+/wucjkHp7" +
        "QUQOk1L+oFuIITSCEZHQrcIQDqXUc2PYCEFEFdZsNsu6hRjC0Ww2BRNCCKSgtDcEI4SotKa5VTRrMQTg7rLUnub2rVY1hkBaHjEA" +
        "YIx9qVWNIZBTEXZ8fFzRKcYQTKs4ZAAghHBaDhrSBxG19+VsD68opb7SpsgQRHvF0rZhUsqSFikxEGZW08GL9I0EhMWyrHLr323D" +
        "RjktfvPXw56j1gf7Dexs99dTnxaI6NROt6dGnEc1LR4dNvHwk3/6/v7HB//Cy5TMLYzAqQWcTy2s4m4gsIcUzKSKAr/+OoofXcPC" +
        "jXEcHUqI3R/xxYPvRza6AIharTbt/aLbSjjrAMzyRSmAiErVanXZ+13HJBwp5ebQFBl6YllWx0aoHYYJIRylVOiF7w3JQESl0Osl" +
        "KqXWkxZk6E236AJ8DBNCCBNl+vCLLqDHRFKl1CrMOJkOHL/oAnoY5vZd3U9CkaEn93vtw9JzZwj3ueyib/E7TDqeu87Sc269EMJh" +
        "jC33OsYQH2H+1oEvQ7h7gZjUmDz3g/ZdAULuH2ZSY+IEpsIWoV43EkI4UsolmKoxCZxsNrsU9uDQ74cJIQQRrUXTZOjBRtjd+YA+" +
        "X+irVqslAL7PCIa+2ajVapv9nBBpa/vp6ekSEZklZwdAKfVob2+v2O95kV6ZdXtBKlHONQAAKu7fsG8iGeYpQipRzr/gVKSUS377" +
        "gwUR+aV0Y1okBjILGHAVAWNaXwxsFhDDsg8t08xwjD9KqUdxmAVErBL9MPNBurJRq9XW47pYrIYBgG3bqzgxLRf3tUcMh4jW3GfX" +
        "2IjdMKC9y98WLm7fo8hms0v99GCEJRHDWti2vQlgJck2Ush9KeV6HPerbiRqGADMzs4W3N3WedJtaUYwxpbDDJEMQuKGtXALkhWc" +
        "v3ubg5Oo2kwqqrwMzTDg5N5GROvnpR+SiErNZnNtGEa12xxWQ15G3TgiKlmW1dewSGxtD7tBLx7jfoX03+McDDH1+aHVMC/uDrd3" +
        "0rZxDxGVlVJfSSlLOo1q69Et4Cycc+5uQKfNvLSZ5CV1hnnhnOcymUxBKVUgoncTMtAhoopS6lvG2JfHx8eVtJnkJdWGdWNubi4v" +
        "peRKqTwRTQHg7u4W3o8Xp/VxF0JzlFLPiUhYllXWUTgMwv8A7yFDzNWi7zoAAAAASUVORK5CYII=";
    private static final String PLUS_SEL =
        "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";
    private static final String DISCOVER_NOR =
        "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" +
        "TkSuQmCC";
    private static final String DISCOVER_SEL =
        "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" +
        "efLkyZOnJ/8H7Kmj1BmqCN4AAAAASUVORK5CYII=";
    private static final String MINE_NOR =
        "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";
    private static final String MINE_SEL =
        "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";

    private static final String[] DATA = {HOME_NOR, HOME_SEL, GAME_NOR, GAME_SEL, PLUS_NOR, PLUS_SEL,
            DISCOVER_NOR, DISCOVER_SEL, MINE_NOR, MINE_SEL};
    private static final Bitmap[] CACHE = new Bitmap[DATA.length];

    public static void draw(Canvas c, Paint p, float k, int index, boolean filled) {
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
        // 整画布映射 24 网格：五格相对大小与社群选中偏大都按原生，不另缩放
        c.drawBitmap(bmp, null, new RectF(0, 0, 24f * k, 24f * k), bp);
    }

    private TencentPioneerOfficialBitmaps() {
    }
}
