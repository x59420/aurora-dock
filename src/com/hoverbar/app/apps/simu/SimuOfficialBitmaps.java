package com.hoverbar.app.apps.simu;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/** 丝目官方位图原图（官方包 5.18.0 res/mipmap-xxhdpi-v4/tab_index/news/dynamic/stream/useinfo_n/s.png，
 *  首页 75x75、其余 72x72，只有 xxhdpi 一档；全包无字体/iconfont、assets 无 Lottie/SVG、
 *  vector drawable 无底栏五格，真矢量确实没有，用户 2026-12-19 定五格换官方位图原图）。
 *  原生两态同形只换颜色（未选中灰 #5E5E68、选中白 #F7F7FF），两态原图原色直画、不重染。 */
public final class SimuOfficialBitmaps {
    private static final String HOME_NOR =
        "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" +
        "N7kAAAAASUVORK5CYII=";
    private static final String HOME_SEL =
        "iVBORw0KGgoAAAANSUhEUgAAAEsAAABLCAMAAAAPkIrYAAAABGdBTUEAALGPC/xhBQAAAklQTFRF9/f/9/f/+Pj/+Pj/+Pj/+/v/" +
        "+vr/+Pj/+Pj/9/f/+fn/9/f/9/f/+fn/////+Pj/+vr/+Pj/+Pj/+Pj/+fn/+fn/+Pj/+Pj/+Pj/////9/f/+Pj/+fn/+Pj/+Pj/" +
        "+Pj/+fn/+fn/+Pj/+Pj/9/f/+vr/+vr/+Pj/+fn/+fn/9/f/+Pj/9/f/+Pj/+Pj/9/f/9/f/+Pj/9/f/+Pj/+Pj/9/f/+Pj/+fn/" +
        "9/f/+fn/+Pj/////9/f/+Pj/+Pj/+Pj/+fn/+Pj/+Pj/+fn/9/f/9/f/+vr/+Pj/+Pj/9/f/+Pj/////9/f/+Pj/9/f/+Pj/+Pj/" +
        "+Pj/+Pj/+Pj/+vr/9/f/+Pj/9/f/+fn/+fn/+fn/////9/f/+Pj/+Pj/9/f/+vr/+Pj/+vr/////+/v/+Pj/+Pj/+vr/+vr/+Pj/" +
        "////////+Pj/+Pj/+Pj/+fn/////+Pj/+fn/+Pj/9/f/////////+Pj/+Pj/+Pj/+Pj/9/f/+Pj/9/f/////+Pj/+/v/+Pj/+fn/" +
        "+Pj/+Pj/+Pj/+Pj/+fn/////9/f/////////////9/f/////+Pj/+vr/+Pj/+Pj/+Pj/9/f/////9/f/9/f/+fn/+fn/////+fn/" +
        "+Pj/9/f/////9/f/+Pj/+Pj/+Pj/9/f/9/f/+Pj/9/f/+Pj/9/f/+Pj/+Pj/+Pj/+Pj/+fn/9/f/+Pj/+Pj/9/f/////9/f/////" +
        "+Pj/////////+Pj/////+Pj/+Pj/////////////+Pj/+Pj/AAAA9/f/64aKFQAAAMJ0Uk5TY2AlrI0/MriOxnrow1QZSjZuadJZ" +
        "WrXPiQ+mvFfxvUV4XLNE5DE39lZTIb5C8K1ixI9BuXHh1Ftle+4Oy073Z31vdCzs6zgjasrRHeK0hqqK1ZeYXuqvxXZ5UhignJnj" +
        "M3AvCj1IczQ1axoQjPQkKBGrfCeoCQjvk67e5mbABfw7+FhG39bMKRRDHwsNghJsX9C7SYcXIKGdngZVzqUb6fPy3IDtTML759v1" +
        "/pGfopraowGkE/oMBJsC+f0HHAPdRwDRNl3mAAADN0lEQVRYw+3YZXfiQBQG4K67u7u7u7u7S93brbt36+7u7ksphQKF9s4v2ySQ" +
        "kkDsUj72/dLD5fQ5kzCZzFw3cF3c5ixbSvJcZWVmEZJ9vwhvTXY+m7JF1QKwjjCJe12NtSIINxEAYQb2w+33T1BWDY8iiwGGOR/T" +
        "og8hrL88aglAyzhfv3BSsTXN+8dFAEuJfW4e0zthLQMIbyOOUV2dRFvdAJFEMElfb+CsDWqIaSUiOVX1A2NtBAgk4sn48EfUUnv5" +
        "8KwOM5gTiVSMbzyELNO85lbym2clA2wicqnI51va7qFs5guelUT9VluIfHIa9ax1PLJnZjb+41p+AL5EUfr3WazKAU6Ra3VpAVKI" +
        "wmw3U5bOnVua4FidAGuJ4gRSlomIWKEagATlloqyJttFrIUAUUblVloqdb+GuJVfM5aBWgPrlFOkj773muuCFvUrBBkQ1igzJy5y" +
        "KnWsZaSejhAERQIYq6FDwIoGCG5HUDus8/67rVTPWl4AyzHD2sM+Qz0O1maA2BUIqmnmefQfZGvDVisdYD1mWEdtz/aIndUDYO5A" +
        "UFNmm2U6wrd8AXZihnWHu34VW4s/GYu++iYE1RrLtbR9XKvR/i0pk2/8dfWMpVpLWypqaduNoNqD+Za+3GZRRX/MsN7ar/f5THmE" +
        "stwbABYgKEOQw7tjP2t5AsxHLDb0OmVvhfVaLA9vgAkEZYwSeD/GMysHndUZCOu00LtWE8daWzF3/rDge9uPkDH677ZdCOqE8B6g" +
        "Ycpi7cUMa1pkP7GKNNN73z4EVS66z1lJW8mYYWWKWgHUNer7EVSiWXz/tQagETOsp9J7uRwE9SlG0jqAGdY16T1mBYJqC5e0cjHD" +
        "CpHe+5YiqHGTtFWFsOpl9vdlyqnBXBlLe1Cx9Vn23HG+S6n1WP4MYxrrVUSlKDpv18QPKLAqFZ7d84plr/S58j5AoedLaesKpqeQ" +
        "WvZOgsrS4foT6ltfRK1SfK/D59WgIPXI25m+yYNRoSly18keTMGQwxQJLXG6n6PpfMi3zs2mz1R47xJ3sXkxu/6X7uNl7ilzlr00" +
        "dfdZ6ym2yBV9ufSENmKorXZRj09XYJ7rY7om/wFG+Dm87E1vXgAAAABJRU5ErkJggg==";
    private static final String DYNAMIC_NOR =
        "iVBORw0KGgoAAAANSUhEUgAAAEgAAABICAYAAABV7bNHAAAIhUlEQVR4Xu2cf2xbVxXHv+c+O7/aJgzatWMDsmWIsjL+AnWjUGlD" +
        "6soE0gqEjZHYTlc8p13FxCZtEtC65YfoGCzIW+yZNvZ7CQUW8UP8QWHil8qPdoP/Rpchkq40g3RLUZc0cdLY7x50m7h1Ez/72fGz" +
        "nS7vL8s+75x7P74/zj3n3ktYfnISoGU+uQksA8rTQsoGqLU1WHPNNf9tTCRcb3O7ZYuU+ABAGwC8nxmrATQRoRFgYsYkESaYaRjA" +
        "SQADgOtFt9s8JaU2NjHxjrH+/uDM/Lr5fL465lXXC5G63TSxjYjXM9MNSo6IX2OmVzQNP5fSdYzo/H/i8fh0vh7kOKC2toevE2Jm" +
        "M5HcyIwPAtjAzGuJqEDbzACdJcIJgI4S1T4Vj3e9qSoYDAbF0NDoh4Xg+5nlPQDepZhYVJ4BDBOJX0hJh1ta1vwtGAxKK1AFFjIf" +
        "78u/+3wPrZcytZsZW4loNcCrchTavuJZyT1TU/870N/fP9Pa2qqtWHHt/VKa+wG8G4CwqUxBOS2Etmdy8o3D/f39Zrb3SgpINXEh" +
        "6t8jJXdKSR0AN9osrF0x1Yqe0/XuzxMRKzgNDasfYObvAlhpV8k8uQkieiSROHsoG6SSAfJ6/S3M2hcB9gC4rsjC5hsyB10ufLKn" +
        "J/xP1a1OnRr9gpRm9yLgpO1NCKHtbG5e88P53W3RgGYLesbDTF9jZtX33c7AgQmI79TVpfZEo9Fke/uujUTmjwE0l8jeKWbtvt7e" +
        "Z17I1LcoQDt27FibTLofZebdAGpLVFArNSPM2jZVgdnZquEAs3yogDEnX/EkkXiaKPFY5uxWNKD29gc/RET7AGwB4MpnfbG/E+HF" +
        "2lp5RzQaTXi9u1uYk7+fG5QXqzrz/dNE7jt1PTSU/rIoQF7vg5uZKaJ8mFKWLpcuItqv6+G9Sqajo7PNNNko4ayYNs2aRp5YLNxX" +
        "NCCvN7CJGXEAN5cLjrJDJO7S9e7n1WePp/OnAH/aGfv0M8MIf6YoQHMt51C54ajCMotbenu7B9Rnrzdwghm3OAGICC/rekR5+Bcf" +
        "211sbsxRzbps3SoTgMvV2NjT88T5uRY05oCPlUYybhjhpoIAqdlqZsbVA+BuJ/41OzqbmtxNoVBo3HlAGDeMiH1Ays959dXXDzDz" +
        "w+WYraxgaZp7QywWernqupjPF/BJCTVjOe3n5GxImoatsVjkN1U1SKvlA6A9z8w32ekGzsqIfYbRHayaaV55q1LWBwH+soPLB9tM" +
        "laMo5eSdvb29k1XhKG7f3vm+VIr/4NzC0zabtOAZIWhbPB4+XhVLDZ8v0CUlvlRwNZx7wSSiJ2przb0VX6zOBrvMF5zzNYqmOMQs" +
        "PqUcxoqGOzyewDMAdhZdDedeVAGzH+l6d1vFAmYqhkw0/WciVMHMZUk62NTk/nYoFLpQ9pCrx7PzXoCjVdi9LtEiwhgRPb5qlSum" +
        "IJUiaN/a2lqzYsX1DelEQNalhkrNNDSMHGAmNTjbXqc516OsNStIzHhK18P7VXdTksWmfZiZvN7OrxKRK5FY+83MlNIVEPx+/+rp" +
        "aaHCmB+vRKWLs0mHmekb9fWpQTW7FaLD7/e7UyntplQK+wC+lwh/FML9uVgsNJq1BbW17bxZCPknAOsKMVRhWdV6ThLRc0T4pWlO" +
        "vKScyVxl8vv9DVNT7luJ+B6APwtwy1yPGXW7xUcOHeoezAqooyNwl2nyERWeqnClizGv8lqjRDjNLI5omjwGuIdXrsRrk5P1nExO" +
        "3CCESijyJoC3Ml9MLl4LQLtsTCUna7YYRui3WQF5vYFHmPFkMaW7et6hrxhG+FsWgDp7mLnj6qlsMTWhPsMIt1sBOsbMtxWj9up5" +
        "h/5qGOFNWQF5PAE1OKkB6y37EGFY1yMqx3/xuWIw9ng63wB4zVuWzmzFzxlG5O1WXWyamSsaOaz0n0OEGV2PXGJwRQvyejuXARFd" +
        "0PVw3XIXs2yqNGoYYeUfZR2D/gVwWTOmle5SC+3ToGGE37s8zVv8M0R0XNfDty87itaAYroe3m4BaHmpQYRHdT2itvQtHIPUYjWV" +
        "4iOF70CtvpGkmBIxM7tc9Il0gnKBo7hEwx3FsLB654yU4mN9fRbhjqUZMCslH/yurk7eF41Gz2btYksp5FpSLLPKmAhdicS6xy1D" +
        "rkpqKQTtHYCjlqXjAPkNo/snmfoXRA6XSNqn5IyYcZK57qN9fV0jOQHNtqKqTRyWHEyGwm7DiOyabyBr7LmKU88OAaJxIbSN8fjT" +
        "r9gCpISqcPOCQ3AAIfD9eDyidtAteCyzF1W4/cUpQCMuF92hzn8UBKjaNlA5RCcJ0PeEmApaHa7Lmf+qri14pUdERCcBc4uuRy8d" +
        "PbA9BqUFq2UTZ+nx4IIQCMTjEXVqwPLJm0Gtlm3AJQaUIqKuG29c+1iu45jKZl5ASqgaNpKXGNCvampS2w8ePPh6Pr22ACklc0cR" +
        "egGsz6e0yn8fYGZPb++zf7dTTtuAlDKvd9dmZrMih1nsVMaGzCARP6Drzx61IXtRpCBAs5AqcxzKboVyyA0Swafrkb8UoqtgQLOQ" +
        "yn+grpBKZZEdIOJAIS0nraMoQBljUtmOZBYJKAVAHaXYa3fMKdgPylWwMh/qLZTRBSIKud3JJ+3MVlbKi25BaYVlPBZuF1CSiIaJ" +
        "+OvNzeuMfH5OPqWLBpQ2UJ6LBfJVByMAGUTmD3ItH/JqyRAoGSClswxXU1jUTcVzOCYEhaWc+redW13sQiopoEyjDl9uoo4knGdm" +
        "dRvMr4VwhbIFu+xCyCXnGKC00cvX45i3MdOtxV6Po5J6RKSWBieI+CVm7biUNUfnx5BLASVTh+OA0sbsX7CkjoBDHd4dI4LKTw0A" +
        "fEII/COZFEMNDak3z51753i2C5ZKDUfpKxsgJwpfDp3LgPJQXgaUB9D/AW4uDIWzJAfLAAAAAElFTkSuQmCC";
    private static final String DYNAMIC_SEL =
        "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" +
        "9JFHAAAAAElFTkSuQmCC";
    private static final String STREAM_NOR =
        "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";
    private static final String STREAM_SEL =
        "iVBORw0KGgoAAAANSUhEUgAAAEgAAABICAYAAABV7bNHAAADe0lEQVR4AWKgIxgFv34B2jkHIEmWIAw/27Zt2/Y7h88Ine9CZ9u2" +
        "bdu2bdvqWv2Xud5BVs+ydzo74h9XZea35apefHDtGoY5DuaQagK4NTfsks0XjUFfel5AdpsDeMBzcIzBu+ScISeRIno/G8BdOfxH" +
        "+YzsnE9vl7QUwM1eA9Q3xcEASPMA3J0TNmNj8SXlfyGUXdIPngJEjo4L4yhrIYB7shnO12TzYjibxqCgpwCRUyVJELQYwL3ZBOc7" +
        "gnMpnC0uVQAe4t96DdIAC6RlAO7Loo0fCMBlAY4h/ePJXgzATcagnwXSCrmXEeH8TMFfEeA4pL+8QUOARE72liDR96sBPBhhG/cb" +
        "6aqQ5zXS756CIUC6kZztYYG0FsBDLuH8yQCEvK6SfvEsEAFSVwuk9QAescD5m+QIeXCV+8nbNOQAO1ogbQTwaJi0/5GMkPZybCy+" +
        "9z4FO6R2FkhbADweMPAsSJ/HCGkuEZxvvFp97jcGb8bE4GOX+oQCmm6BtI0Hf/x7el+G3scKv40nVXJrn31ln3MSyC1kpBg5Nzxg" +
        "3uNJCWDPcQwcC8eUXXOs/ynj7WwgmsQxcWxZKTU3UyYdOLNoFsfIsUY+2EuefPpBHCvHHEmv04IT+kkcs9uZ8lecwI/i2N1MCBeT" +
        "4FMtti1ffso/9LOYgVR6GpPgczWWAC1VQFgqATqogHBA6t5j/A6IGUglCCpAASmgfA7IcTDFGLzHC170eq4CyggnAcBjAXZLkc4o" +
        "oCSdDLOC8Ch9N/iaAsIJF/tfexSQvB51Jy8/kGIVkDx5fp+3qhWQfXWzEumiApJBPUOQJigg+y5LYcrjiAKSS9N9vO9PSlBAljOK" +
        "lN9+BWQ5XauA7BuccQoo/Mi7qpag0FXrjRC7vwoIwBMEplvwNEQHivcYg3rBR4B1qnELQalA6Y7rVCO4nSkQcDZJAaUbAC7W9aDg" +
        "LvtV0mi/r0k7gTfaAXiMPu+c1jPprkYrADeT7jMGtQPWehRQMqTLwhRBAQVKASkgBaSAhBvWfCNmIAHarYCwWwI0WwFhtgSohgJC" +
        "DQnQK6QEH8NJYAa2k/YjSPCpRohw0pUix4elx+HY3Z6qKOE3QBxzpP/loL6PANWXaQglKZqrG8fmvuQIbRI3XtHUuyXHMsLe5kQI" +
        "ilSDNIe0m3Q1P00fkn2enRzDKzd44dJLL72uA5FYJABZvXmFAAAAAElFTkSuQmCC";
    private static final String NEWS_NOR =
        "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" +
        "kAXZ/wA/1KshLy3rigAAAABJRU5ErkJggg==";
    private static final String NEWS_SEL =
        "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";
    private static final String USEINFO_NOR =
        "iVBORw0KGgoAAAANSUhEUgAAAEgAAABICAYAAABV7bNHAAAE5ElEQVR4Xu2cXWgcVRSAz7mzu25T24paFfyLBkQU8cVSfRWxgqC2" +
        "JViaZGe3kTXTNGIRFH3Q0QdFQSqm6WwX092ZJKUS2qogWBFfNdQXkYoI0TQqqFWxaZpusjv3yLiN5mczM925M2k2d173nnPP/e45" +
        "5/4vgvxcCaDk405AAvLwkMgBERG2tz+zjrEL1zAWvwcAHiWCexGpGQCvqtpLfxPhGCJ8DQAfc17+hvM1fw4OvnsOESlKr48UUDab" +
        "3TAzw7Zyjo8g0iYiuBUAFI8G24hwmghPMkafJBL8eD6fPxsVpEgAOV6za5f2sG3jqwB0NwBcWWcDJwHwlKLQK4cOGZ9G4U2hA+rs" +
        "3Ht1uVx6HoCeBYAr6gSzUGwaAN+Jx5Nv9ffv+0uQzppqQgWUSnXfgWjrRLQdABNiG0IziHiUSNEtq+97sbr/1xYaoCocPkhE9wFA" +
        "WPUQIn5FxNrDghSK4U5YVSoX9hPBjhDhzHYzIcKRWGzNnjDCTTggJyGr6u43APhe8WG1VCDRDADbZ5oHXhSduIUDymS6ttg2fCgw" +
        "IftNL9OKAo8XCrkTfgX8lBMKyJnnlErKCQDa7Kdy8WVwJJm0t4icJwkD5IRWJqOpnENvgHlOUGaTjEFPoWCYokJNGKC2tp71ilLJ" +
        "A9CTQVsZTB7ft+1YdmiodyKYnqq0MEAdHU/dxljsMyK4XYRh9epAhB84rzw0MPDej/XqmCsnDJCqao8R0TEfaysRdrvpsBFxm2ka" +
        "H4moSCSgg0SUFWFUUB2ImDdN4+mgeoSGWCqlfbl8o9dCFDhiWcb9lxUgVe36lQiuF2FUUB2I8Jtp5m4IqkeoB6mqViIiUav1QG1D" +
        "xGnTNJKBlFwUFpmDJCC3HpEh5uGvMkl7AFJVTQ7z7iEmJ4quPiSXGh4hJherHoDkdoePWZfcMPMBSW65+gg1uWnvAUke+/gINXlw" +
        "6BuSPHp2RSUvL/jwJHn9xQckp4i8QOUDlLyC5wPSSioibMt1JTX6UmyVgDxoSUAS0KUE1OKy0oNEeFA6nU4SrbuRscoDtg1bEelO" +
        "IrwJgNYH65+opHECkX4mwu8UBY5zHvsC8dwvxWKx5GWBqwfpus5GR89sYox2EvEnAOBmkVdmvIwL6XfnKcNPiOwDzvFwS8vGk7qu" +
        "86XqWhJQa2ursnbtdTs5t18DgFsAgIVk8HKpdaCMM6a8fP7874eHh4ftWobUBOTAaWq6tpOI3l7G63RRgZtExOempv7orwVpESAn" +
        "rMbGzrRxbh9YBXBmO2GSMWV3c/PGoYXhtghQR0f3ZkT7CAA0R9WFl0k9Y0TKjoGBvpG59swDVB2tmt4k4nsaMOd49QNHZPsRp16Y" +
        "O7rNA6SqPS1E5c8vJmUvhY34+zhi/EHT7B2dbdw8QJmM1m7bZDXAUF5v55GiYKpQMAZrAkqltKMAtK1e7Y0hh8csy9heE5Cqdp0i" +
        "grsao6H1tQIRvjXNnPMq8t9vXoilUtrZlbN8qA+AtxROWJaxYQlAXZG+KPY2dnlKWFbuP8dZ4EESkNMlEpCHY0pAElCw3CU9SHqQ" +
        "9KBgBKQHBePnloNOr+KV/CzVccvKOf9Ks3ipkU5rL3FOOgDEg/XBipUuM4Z6sWi8XhNQ9XqK0s05Oc8ZnY361fSNM4YHEwm7b+67" +
        "e3lw6OECEpAEFCxL/AMZ4XVnwSmWHAAAAABJRU5ErkJggg==";
    private static final String USEINFO_SEL =
        "iVBORw0KGgoAAAANSUhEUgAAAEgAAABICAYAAABV7bNHAAAEmElEQVR4Xu2cTYgcRRSAv9eTmemeaCKzBw2riasgoogXQ/QqYgTB" +
        "n3gwaNCDEMFEUARFDxo9KAqiYBQS8KBoiAcTFQQV8apLvIhERNBN1izRww5GzXTPbraf1GR32Z/Zqdnp6llnUn3tqtfvffXe66rq" +
        "Vy34qy0B8XzaE/CALB7Sc0CqKrUaF1cqDIlwgyp3AjcCV4pwidFXlb+AE8APInyuyo/1OpPVKv+IiPbS63sKqFbTjVHEvcAdwFYR" +
        "tqhSaGewCDOqnASOAV/EMUerVTnTK0g9AWS8ptHgdlVeBK4HLurSwH+B4yK8UC7zVS+8KXdAqlqdmuLpNOUJoNwlmKXdGkHAm6US" +
        "r4lIzZHMlmJyBZQkeo0I+9KU+4CSY0OmgoCPVdkXhvKLY9nz4nIDZOCo8gFwE5DXc0zC/l6EXXlBykXx2bDan6bszBHO3ChrEHC4" +
        "VGJvHuHmHJBJyFNTvJKmPJlDWK0USSbc3iiVeNZ14nYOKEl0uyqfOkzInaaXhgh3h6F82WmHTto5BTQ7zzEKbuvk4Tm0GY1jtruc" +
        "JzkDZEIrSXgYeCvDPCcrMzNPejwMec9VqDkDNDmpGyoVDgL3Z7UyY/+P6nV2Dw3J3xnlNLs7AxTHOgJ8DVzlQrEMMn4DbosiGcsg" +
        "w/08KEn0LuCIbW3lQmnb2g3YEYbymYtnufSgA8BuF0o5kHEwiuRRB3Kchth3a/j2WspiNIrk5v8boD+AS10o5UDGn1EklzmQ486D" +
        "kkQTVWer9Uy2idAIQwkzCZnt7CwHeUCW4Yhj9SHWjlEcq0/SFkD+Nd8OkJ8o2nOQX2q0Y+QXqxYP8tsdHcy6/IZZB5D8lmsHoeY3" +
        "7e2QzNdU/9nHMi/yHw5tKcl/erYRatb6+OIFKyZf/mJFdL6BL6DqAJQvwesAUj81cbbl2k9Gr0ZXD8hCywPygFYTUMvbeg9y4UFj" +
        "Yxpu2sSwCLeoNgvBrwUuV2VDtvHpTW8RTCnMKeBnEY6q8u3p00yMjEhi06CtB6lqEMdsXbeOB2ZmuAe4wmXJjE25nO6bytjfCwU+" +
        "OXeOQ1HEMRFJV3rWioBUtTA93QTzkgibVQlyUnhNxIqQqjJeKPB8scghEZlppUhLQLNwHklTXlft+tjAmhi+2oeKYMr2niqXebcV" +
        "pGWATFhNT/NgmvLOoMOZg2kgBQGPFYt8uDTclgGq13WbCIfN8aTVjkaftz+hys5KRUYX2rEIkHlbDQ/zapqyd9Byjm3wTE4KAvZP" +
        "TPDMwrfbIkBJoler8g2w2SZwQO+Pi3BrGMqv8+G30NBGQ3elKe8PwKu82/Ez5z4eKpfFHMJpXks9yBwv2tGt9EHoJ8KRMBRzfKsl" +
        "oOOqXDcIhnZrgwg/haGYU5EtAZ3pl+VDtwBs/cyyJAxlY0tAcaw9PVFsU3at7keRzKeeRTnIAzo/JB6QxTU9IA8oW/byHuQ9yHtQ" +
        "NgLeg7Lxa5eDzF9WLtSV/BzV8SiSLS1n0o2GPmf+haFKMdsY9GdvEabNv0bKZXm5JSBTnrJ+PXvSFHOc8ULzpPEg4MDZs7y98Ny9" +
        "/3BocXYPyAPKlg//A4FJF2d4VRvTAAAAAElFTkSuQmCC";

    private static final String[] DATA = {
        HOME_NOR, HOME_SEL, DYNAMIC_NOR, DYNAMIC_SEL, STREAM_NOR, STREAM_SEL,
        NEWS_NOR, NEWS_SEL, USEINFO_NOR, USEINFO_SEL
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
        // 原图画布整幅映射到 24 网格，再绕中心缩小 0.85，与换前描摹同视觉大小
        c.save();
        c.scale(0.85f, 0.85f, 12.0f * k, 12.0f * k);
        float box = 24f * k;
        c.drawBitmap(bmp, null, new RectF(0f, 0f, box, box), bp);
        c.restore();
    }

    private SimuOfficialBitmaps() {
    }
}
