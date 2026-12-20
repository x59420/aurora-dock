package com.hoverbar.app.apps.jd;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Base64;

/** 京东官方位图原图（官方包 16.2.50 main_bottom_tab_*_ai.png，首页/逛/消息/购物车/我的两态；
 *  iconfont 真矢量两态形态重叠对不上原生、逛选中无真矢量，用户 2026-12-19 定五格用官方位图原图）。
 *  两态原图原色直画（未选中近黑 #11141A、选中红 #FF0F23），不重染。 */
public final class JdOfficialBitmaps {
    private static final String HOME_NOR =
        "iVBORw0KGgoAAAANSUhEUgAAADwAAAA8CAMAAAANIilAAAAAe1BMVEUQFhoSExsTFhoTFRsUFBwQFBwRFBoQExsQFBoQECAQFRsS" +
        "FRoQGCARFBsQFBsQECARFRoQFRsSFRoQICASFBoSFRsQFBoRFRoSFRsQGBgSFBsRFBsRFBsRFBoSFRsTEx0RFBoSFBoQFSAQExsS" +
        "FBkSFRsSFBsAAAARFBpEQf9WAAAAKHRSTlNQn1BgQEDvYIAQYKAgz3AgzzCfEICQf9+gII/vv6+fULB/MF9wj3AAHDqkAQAAAYZJ" +
        "REFUSMftl9lWgzAQQEcryhIQmlBEoFVrC///hWIWIJCEhD557DxxprllmlsmA7Q3BBg+e71eLle0CUZ1R+OI3OGs6ngUmSt8Htg+" +
        "vt3gQyfFpwv8zgvOSWGiVTDeMyIt27aM2XWD7WCUsvURXR+88W9CNjDilRKR8PlvQOuwUETGlK9TBmpF1cs0GbLk89kMH9Q3ydSb" +
        "Dkq2nBdYKmnQKFrQXNkRq2FZ0TxUymChKNc9BktlMN8Ton98F8rApGgeYScrA2mbq8zcd2bKwKzIrAxWFOloqqyHsVHRQlkzKoN1" +
        "RXplINjavl3HQhnwBusCC+QD/O1wDuLSHa77DQuiegtc55h69rbAT/xPcof/PnwiZLcV3v3mHzfCRNNN7/A/hL9oF7aH4ylc0maY" +
        "2cKILsfilCzUdWtgWnU6HLGs8TfIBsbsoAsHOGDnVdUQKVh/lnMPbIIo8Hi4e51jwHSsSNxYIg80YWGPDlPPMEqVUWWJ7rFiAsRe" +
        "QlYj8bDdS9lNb3Sr8QOFJgncnplC+wAAAABJRU5ErkJggg==";
    private static final String HOME_SEL =
        "iVBORw0KGgoAAAANSUhEUgAAADwAAAA8CAMAAAANIilAAAAAjVBMVEX/ECT/DyT/ECT/ECT/ECP/ECD/DyP/DyL/DiP/ECL/ECP/" +
        "DSP/ECj/ECX/DiL/ECT/ECP/DyP/DiL/DyMAAAD/ECP/ECT/ECP/ECD/DyP/DiL/Wmj/aXb/S1r/0tX/4eP/8PH/////0tb/w8j/" +
        "tLr/PE3/HjH/LT//DyP/aXX/eIP/tLv/lp//pa3/h5GQXmHvAAAAG3RSTlPPv6+AkCCvz59woF8gMI9wUO9vvwCfQGAQ33+ClsrB" +
        "AAABYUlEQVRIx+3XXVOCQBQG4FOEpIVEGhxQQ7LgVLj//+dFhRsuy35pd753O8wzMPsy7AGWJwQU1zCNogSdsP9E34lztMdhTF2y" +
        "e1t8x61Cj+Cc+okTGzwnIVNjjLc0SG6I/YAkmRthPyNpFqjH4YiVbTooKtJqUFUkRqwMLOygMtBUpKwMdBWpKgNtRWImOMShoe1v" +
        "OhhUNKo7/Eg2ycI+zskyU45NKpJW1mIMiNw0GFckqQxcLVGAsCDn3IDnjlNYOt960m4Yzq5cKFzjT8+JC066l+SCT8WsfK17y4pt" +
        "i9oUs7LNfsNp0S4HegTX5W+KXcPY/rlbNWa4KmVhho+9KYa2Md/ttcB3tVVV68/tQb6wyr7nt9UHY++r6vJunxWHp2B0wXg4JR2+" +
        "vgE/Yh0+/CnHaH1eZfh3uCcu28XHisjOescDzYPFk8epOEr5M8N5KPZQNj4mkafN0Y8W/NcfnTZfK+LLJOD0I5oAAAAASUVORK5C" +
        "YII=";
    private static final String FAXIAN_NOR =
        "iVBORw0KGgoAAAANSUhEUgAAAJAAAACQCAMAAADQmBKKAAAAllBMVEUQEx0RFBwTEx0QFhoQFBoQExsSExsSFBoQFBkQFRsSFRoQ" +
        "FSAQExsSExoSFRsQECASFRoRFBsQFRsQFBoQFBsRFBoQGBgQEBgQFBwQGCASFBsRFBoQECARFRoSFBkSFRsRFBoSFBoRFBsSFBsR" +
        "FBsQFRwTFhoSFRsRFRoAAAASExsSFRsUFBwTFRsSFRkVFRsQICARFBpTRKktAAAAMXRSTlNQr1BQf2CQgHBgoDBfn5AQn88wgHCv" +
        "ICBAIHDvIM9wj7B/v4/vb1Cf3wCfoEBgjzAQe79SWAAABwNJREFUeNrlnGtbozoQgOPlFFu1tbZloRSr2WwbWHKE///njm3dyuQy" +
        "CTSAz575aFBeJ3PLhIRk30zIXwBUvu+EEMX7twAqRc6rT+H73dBABWUVEC4OkJtCHKUoNn0ClW8SzQnpS2MHYXS7i/sB0uLoJV3H" +
        "nQMVvGokdNcpUEyrxnI0r46AfrGqjaRxN0AlrdrKWxdATa0HzlvsHehXdZEkL36Byp/VpfLmEyhOte9g8zx3N6ytP6BYZz4sj8rD" +
        "YLhyJdr7AtLxsEV5HodKoh9am3sgMgM9MxQny2bggaP1ltGUX2hHpAEPDeEji/rg4/kXJyrRy+VAKg+7k5+5rg+/fv08VJH2wYes" +
        "Xao6A1DMbOr5kAiMg3/HGE0ZDYoWQKo9TzVPLQ0aOtjXCIvf+6IhkMLD/tE9xjHiRctaQAdUyjz8Wfert+CZG3l43K480QHJIY+H" +
        "dp6qzBoSVfvYEehWrmtKB54nm425Zl5ize9OPJXWTBct8pwCFLfiWekNYtS8qiQWB9PylE/yHw4NPrNoXMLJQHvp+dKpKgnMGZE3" +
        "JCKoAWn9S33HExZ6x5Y6RfqfCWZAWh51DaJVY32GI3FIZUFOteqiCJD0C7p4qBa1PHTP5eGYWnyNIL5z57RkbMJjqAV2BqDYaqma" +
        "IjJtyKNDSmI9EKxAuVvRVrZZni6Z0YxqQMI2Ew8qz7RlSyHkpkBPTNMxVnlUc7xr3XWRiLgG6Nbyr6s8+qqkHdGLAhRbJmxXORS1" +
        "TQQaZFLKQHujIxqK7Gl2oSy1KiJaBT3Zi9q77GIBMS2VgPb4hO19ms/ZjJjG0YhOQXfWoi3MfIhupUk0GYrbDGhSeuGBi/FPsyaa" +
        "rDq2TNjEW9seqEjUgASqoGvXauwyFT3WgCiqIN6RfqQXJ19AMaogmONSr1stkeJnRHnlGA0XPPQKBObs5QxEMQVFlpx7mVzJRnQA" +
        "mqFBeu9czl+aP/gfoGtsCQobd6FvoHu5P0Ck9SVu0t4VlGVMWlQQyYSesEn2ryBYN998AqFtHmbskvmRieRmRHKjEvOxG+wvvwtR" +
        "tBgdSTmAQENPMS9IsE2jo+p50Xh0Kfk9gVaCmtCrw6bRQ9NRoQLNsbg3dwqKsXbN5zSqAUKjkG2prwTPacNRFQiEJixvICbE0QUv" +
        "OqoCXWM2fW1smwDB/ifLqGrUAWa2SzebZqge0dFAcfsrrBgM3CpFimKjo1dKYKRY5Ju47TFFaH8YHaVK6mCYH02UItxSrQdNR2U3" +
        "JjN0f8AV6POdpvWseVTJW+QedeyJaybLwvE0X5aNR0eyj5MIdWxnDbUVLuctIlDH7hooUup1EqAdlq6Blkr5R0ZopAnabS23Ks9O" +
        "BkOuUB0I2w6Ux5XrqZggFH1lbc3Bs46BCheg2iSPuwY6hRXCLQXPolEHOM55CvdS1Z+YMhlVgX5ou6Urdvgkxolnx+S91FOzPTHZ" +
        "30htNjAbUAM5t0apOH5TsRFU7vpiceioIoLXVs0ErMk5r+xBbKb0Pb0CBeZ9w8Blzqa+gZCN+rFL7jhMrFegmfkLzNAlVh/mzCuQ" +
        "WUWBW3p99A1k2qe/c+97egZSduaO7owGMQHnzGscOoq872z7khkYXuAQqVtoabw6tQQYz5f2r+Jh+ugC6CjlZuO4IyKAEZF5xxWP" +
        "g0LrE/zDUqD1IvVJuiGT4YHAatpSU/cidYRHstR9PtqvgJUYWJelwwDVs0cKltI8G9zNuKXZ0DtQAtsxwwQi0JIhoPH78h2ARsO7" +
        "GQQSw1s1BLof3Kqhl8ENqEGSx70ERIc2ItDEI7AOToYAAt15otvMHzC5Ton2A4x+hYLyQ6pHkgH8DOQKIi9EgkGdrCqJvBDpPzZK" +
        "Rb48idVuSBN6PQFF1YAqiuHHg0Qxq75TvryUVnsESdwrEIezQzSNHTqYgp7OX+ktLj4w60NBx4aVtvf10BvPrexPRNtpSp574inA" +
        "a/+tAUkqSvpxNemb37AGpBy+euuf57SjqA2YLQ9eN50vpunUfgGFrOpVSco57FNaJ/pK8jMgdagkoZw7zGQgTU836UhJ5Vpt1kYq" +
        "UPZbc7apg5q22DJza50Ye1nnefOKtBG5dv/hfIQPAs1+Nz4o24Blt15x6yEzgqwAgJ5W6127m1g2m0KstyuOXY1R+wZZOTSJnypk" +
        "PKV0lef5NjiJUGV9+Pn24xlKU+50Q0f9zIF6rPT5kmssWgk4c6A5eDub9MsDt4q0h7fHPSoplQoL/fH2sC8lsYX8atONBL0oCd4B" +
        "gQNl4WgIHPSajW7nje70XQT0ZpSukBgVxp6G5TIb7UHZC2EWEdZhsd8/FI4ncz8sfDUV1uzjdodVGZFgReetbmpifL7KA0EcEyFp" +
        "mimjKDokrM9UNs018ifJkeh50zgf/w136f3PgP4DYbJ71y7wZO0AAAAASUVORK5CYII=";
    private static final String FAXIAN_SEL =
        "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" +
        "4fFbqdcAAAAASUVORK5CYII=";
    private static final String MSG_NOR =
        "iVBORw0KGgoAAAANSUhEUgAAADwAAAA8CAMAAAANIilAAAAAh1BMVEUSFRsQFhoQFSASExoSFRsSExsQECASFBkTFhoQFBoQFBkR" +
        "FBoSFRoQFRsQGBgQEBgQFBwSFBoQFBoQFBsQECARFRoRFRoRFBwQEx0QFRwSFBsRFBsRFBoTEx0SFBoSFRoQFRsRFBsSFBsRFBoA" +
        "AAASExsSFRsTFRsRFBsQGCAUFBwQICARFBqkdqCUAAAALHRSTlOfUDCfkJAQcFB/cO+gYCAgQICAcCDP369Qb4/vsFB/nzC/cK8A" +
        "n49gzyBAEDguJ3YAAAJZSURBVEjHpZd9f+IgDMfZztvp1K6dlj303BXbirS8/9d3XcAAfVr4mL/6Qb4khuTXlNV3GJtZ71p5aSoh" +
        "RHM5t10MfPwShfZNnBURPgk9YUIS4I9CzxiXP8BtrheMlwtw9+ltbDL5nqapzCruVr9mYYVuxevR35Tsr3immobVzYNIx7lJdxO0" +
        "g8tiHgX39uxtOYaVZZ/nC+rV0moI25iH+Zx0jpHfYLucLBezpfMQ3pBYpC8+rIgs0q0Hm5WE0oalFzjAEhYyWhMfYLNEGBxzqgQI" +
        "3M3QcUKFU9i+tjAc9Y+uPrBfGFh5+Ytw/QLwwb93uusMYHj8EwMfbNysfoIgyhg4AaTr4TTqnrxOaHsYYvgbB+9MnbD697C6jk7j" +
        "O+/RF6bsm1n18A6rzdTuFZtG9amsbO9+Fn6vQ1n96mER3LIRBRNIdSsG27JbjONkfhnCJ435M9eggbjqIL50Gpau43zY9OzDCH4L" +
        "lp8KFzYcWzntc2KB8DBhXBcrWwv9nxYW6O8kn0jYXVdlT4myN9MOrH68pzxNil5i2EdsDOxOuklsSXMNIga+WgVgt+6MlqHEE8AI" +
        "18wTwPo9zrURzH0g+iLqnlD0672O0MANOrYvOkEXQeV61sImf7wjsNzzw7BpoNSJbBaOFXDvWyLLBzNJQqnwcjC5sEB+lv/0h9Gl" +
        "IhmMUiaexbddayfpYjTEMXd5y2gw9TBvSpl9vx/POL/nyWhwhaC3sh3bWmaNNzKvutHIvNE0y9OJYZ2TUP48+ZlAgcV65gPl8CMZ" +
        "Tv5hwvZi1pqVLKM+yqj2H0V5A6v0aeI4AAAAAElFTkSuQmCC";
    private static final String MSG_SEL =
        "iVBORw0KGgoAAAANSUhEUgAAADwAAAA8CAMAAAANIilAAAAAgVBMVEX/ECP/ECT/ECT/ECT/ECP/DyL/DyP/ECP/ECT/DiL/DiL/" +
        "DyP/ECT/ECD/DyP/DiP/ECP/ECj/ECX/ECT/DiL/DyP/ECD/ECMAAAD/0tX/8PH/4eP/////aXb/Wmj/S1r/w8j/tLr/PE3/LT//" +
        "HjH/DyP/h5H/lp//aXX/pa3/eINM68iAAAAAGXRSTlOgv4CvkM/vUI9/b79AIK+fYCAwcI/fEJ8AA30ZJwAAAaJJREFUSMfF19Fy" +
        "gjAQBVCgBLSBCsHEVqlicUX4/w8sWq1IFsmGzvS+wcwZAiGbjfM+Ic7AfSWS2eKNc76YZZGi4HTOA+iGe6khDjkg4YkBfpUwEJmM" +
        "4IjBk8joGV7CSOaDOGYwGpniOJYANH3HIgCjBELHsaFtddrHZmPujfyGCRaAPeI5kLLsYgHERB0sqZjdcQLkJL9Y0rG8YYsHA4RX" +
        "zG0w/8ExWEVccGaHvQvmdpifsQLLqBZHtjhqcWaLsxb7tthv8YstXrSY22L3XzHyzs2+ebje7esDjh3t7jbP883nndbtdYF/MG2q" +
        "ynV+znrfbHfbU/VxucqP6FRpq/krx1KhP4le/I6ILUr091T6VlHWPbpuBhYGOldlvek8tTmgM3XGHj6Nu6YqiqKuToehdTGhDKUT" +
        "CqB7rZ6hDU7+ouhP227oby07uyS5CIru5k4sZN5jW8Hog+40NAHB9hsawgfXWilCJ6U3cSvzMYt++2jeDTG9cTUetK+0ltm0hWNI" +
        "s264oGWGHROMfi83xA8o3rgcPhopxx3Oys+EIp7ojPINWpzH5TT9PvMAAAAASUVORK5CYII=";
    private static final String CART_NOR =
        "iVBORw0KGgoAAAANSUhEUgAAADwAAAA8CAMAAAANIilAAAAAeFBMVEUQFBkRFBoQEx0RFBwQExsQFSASExoSFRsSFRoQFRsQGBgU" +
        "FBwSExsQICASFBkQGCARFBsRFBoTEx0SFBoSFBoQECAQEBgQFBwQFBsRFRoRFBoQFBoTFhoAAAARFBsTFRsQFRsSFRoSFBsRFBsQ" +
        "FhoRFRoQFBoRFBrOi66mAAAAJ3RSTlNwr1CvXzCfkJ8wIECQEHAgz7BQf4AQIEBwz++AUAC/YGCgj+9Q33/86cyTAAABvklEQVRI" +
        "x63X23KCMBCAYay1J6TaiqVFQrQY8/5v2LKHhKKV3bSZccYLPkV+lonZqfNda03Syjwst/oDTtNZR7pNwTvCvknA36/K9fglDZsK" +
        "fnUi3sJ5l5plV4yN8+pVbxivfcJ6JnxIwXWBeJmC/RGx7d9/KK4X/E6L+BWwIlLbgxzxkzY05HlEjKELOcbjs8EnvYktnGlNqTD0" +
        "UYwrnEPCEFr+PLE4SYQh9L0Yl3h4NvioOzE+DG9PbWjMzFgZGjMzVoaGo3kklaEXmDlgVWjKHLAqNGUOWBUaMpcRq0LPMXPAqtCU" +
        "OWBVaMocsCo0ZQ5YE5ozR6wIzZkjVoTmzBErQnPmiBWh53ySAStCc+aIFaE5c8SK0Jw5YnnoRTjHiNfSVjZsniJeSjdU8C0PPzHc" +
        "N34zaU+eL/YAYwHf5tcuWpHjUc6McKXYFDRjbHZiW5ozLNaluYDNjWRD5ipzERuzn13fk7lZM9o+pq7/wznuRydWYcvmDBd9//p2" +
        "yq5c+FcxwJ+0o5RM83gweN/8LBjI8cOAZjzeAdeeu+PHEA8Gzsvva0t/h4pLgzE50e/x/IapqtZ3u+mn2H7tHbIvd8GtpT9zPdIA" +
        "AAAASUVORK5CYII=";
    private static final String CART_SEL =
        "iVBORw0KGgoAAAANSUhEUgAAADwAAAA8CAMAAAANIilAAAAAh1BMVEX/DSP/ECT/ECj/ECX/ECT/ECL/ECX/ECP/ECP/ECT/ECT/" +
        "DyT/ECP/ECP/DyP/ECT/DyP/ECP/ECP/DiL/ECT/ECD/ECD/DyMAAAD/DiL/S1r/Wmj/aXb/aXX/eIP/h5H/tLv/lp//pa3/0tX/" +
        "8PH/4eP/////tLr/w8j/PE3/LT//HjH/DyOtfV/eAAAAGnRSTlNfzyAwv3BgkKCAr8/fsL9A71Bgj3AgEN8Af636UzoAAAG7SURB" +
        "VEjHrdfZcoIwFIBhXFrFhSRUQ6wo1SpSyPs/X9WshCjmtGfGCxy/KfKbFKIN5jhJGWgifp9s+AcM0xGWOoHgWGJOAPj6QtkNL2GY" +
        "ofu3BmJ6P+84ZNKhwmzBgwdvFJ5zwLxJPIVgTAWeQDAnAqcg/C4wAWEk8BqERwJTEJYXDBKaY5kKFHqsMCT0UmFI6InCkNArhSGh" +
        "kcKQ0COFIaHVkoSExgbPAZk1ngIyaxweOjY4BWTWmAAya+yEbqryWNvHh/LSuJk1dkJ/lWV51rwuTtfjys2scTt0Xor5vhyKw/Es" +
        "j3Ins8Gt0NvSN1sns8Ht0Pm5Q097N7PBTuj66NCi6WQ2uBO6zitNq33T2bRt7AvdfO6KYr/7afyZDV4Hr2YL0+DVbOHAFZ218Tx0" +
        "Ndt4ErjvtjAKXVM2DjrvjDkYhf5hG7M4ZAty8cs6Zh7MSPbK90XMi6/rYzZ4Khcz4tw+Quf/MBL3oz1D05h0ME1u+1rvqawz/VRh" +
        "ffZD3lH24Mw8VUTuu7d/I89m5NsMGHN+AQ8G+bYhxhL7Z/v4csnHIepbGOO+C7Yy52dfXDTmOKa9qdIBX4gL8wuvQepFZ5yMJwAA" +
        "AABJRU5ErkJggg==";
    private static final String MINE_NOR =
        "iVBORw0KGgoAAAANSUhEUgAAADwAAAA8CAMAAAANIilAAAAAe1BMVEUVFRsQFhoSFRsSExoQFSAQFRsSFRoQGBgSFRsQFBoSFBoQ" +
        "ECATEx0SFBoQEBgQFBwQFBoSFBkRFBoRFBwQEx0QFRwRFRoSFRoRFBsRFBsQECARFRoQFBsAAAASExsTFhoRFBoSExsSFBsTFRsR" +
        "FBsQGCAUFBwQICARFBosFHJDAAAAKHRSTlMwUJ+fMDCfIJCAgBBQfyBAf3Dvr1Bv36DvvyDPcACfUK+QcGDPIEAQAK90BwAAAi9J" +
        "REFUSMetl3F7oyAMxrPbVm3djrXrUbO1na1V/P6fcM8BVowJsOcufyo/AkLyvsLpHwKkF6a/nhtEPF/7n8I91sM96ubrB3CrBxK6" +
        "zYQ7HJjQXQ78px7Y2G3T8Nt9p+djq9T+2Nz38JqCRxbV9EyhQAPLajV/rHz2bQzu3JiDoQusLu5NH4Fdgg13LGu3JCPCbtElfyMu" +
        "y4lDuLOJtXQZb/bAjAC3du5CgotFaqBTr+QiOvx9/8nDT/HEp9OzHfCbhY/2csTqF8lZB/A7cw3mYad/ZOHb8haQUGTTAVyTHQnf" +
        "e8fC9nPEmxYZ8r9gu2wTYysZ1sk9P5HrS4+qjcEv5CYAKZsyBv8iI4Cc4i62abuxBxau6sS6XdUZvqoO0XL2iVdCSSq5CU19ppfa" +
        "kGuxzzzrmiOKPUyJwjL2qHm5A9PkOLrjGuscrm6CLHkB01HFKLw0YD9Xay8kRVyrRnrA1r/6uI5SRdmlShaTsNefiHoS3AXL6PMo" +
        "SzRKk+MMDOsMVlm2QnIGjC2BLEMi2BKQ0tZYtnul1LFE0ZYAb0hQBZ/H7BvelgDHrhaHUhw4GtKGxKucXtKwYEuhEY3nzwqdNzMb" +
        "uZM4WxLUO+SYGcnUwHzRm7jcEFMDs0XrlD2fmxoI+3nMU/gjq8PUECbepP8M1mFqCPq5LtKwU4btDMaEiyKpMYS7vB1PfsoE8Au1" +
        "Zym1awM4ra6sEgfwQx68p3BV4m2d+x93wWZt4n90OfEN7LKrJcXEtv8AAAAASUVORK5CYII=";
    private static final String MINE_SEL =
        "iVBORw0KGgoAAAANSUhEUgAAADwAAAA8CAMAAAANIilAAAAAh1BMVEX/ECT/DyT/ECT/ECX/ECP/ECP/ECP/ECT/ECT/ECX/ECj/" +
        "DiMAAAD/ECP/DiL/ECT/DyP/DyP/ECD/DyP/ECP/DyL/ECP/ECT/DiL/DyP/ECD/DiL/ECT/8PH/4eP/////S1r/PEz/aXb/tLv/" +
        "aXX/pa3/h5H/HjH/LT//DyP/0tb/tLr/w8it2z8GAAAAHXRSTlPPz79goJDfr4AwIJ8An29Av68g71DPYHCP3xB/jxRPGokAAAGx" +
        "SURBVEjHtdZ/d4IgFAZg98MWVoOBWrim5Tbzbn3/z7fackFd4DLP3v84nicQ6F6T+YgkrgdVuS60AlWINa/icC7AzIzTcanhMiKj" +
        "YSkAy6oiYK4Aj86C+BGcudIJ3V7rC8zAG115sNR+DMKDFxBK6cQsaEFVLizCGKYOLAkWlAMvKBg4jjUJpygmrfpw1ijOaRgqDE+J" +
        "mGE4JeIcw/dEfPevuG3BOcoDG9Y1zXs/DPp903ToLTFwadpDPttt32/f9t+DLnBUv5dk1yDZDU8L/HpO7JmtnGee4fh80G1t03qD" +
        "7ZeFubnBBn/pdujV9hSDTbf/qOv6tduQioE1NaX62gVQjCiAc6kC9tZX9HnEoq/bjfdPrbJAo/NoxYItdjmixTob1hOluWMfFcc1" +
        "l4TPCl44t5oHcLXy7fbKi2Xx93NmOupq211SEZokw7EkNTpz7jOuNLHRYQVwQaz5RhFLrgsvvVklkYu2Fj7gZ4jI1MZSx+DheyqJ" +
        "fmNj6hO+icPCxAwiwwy8jMVLA4tYLAysYrEag7WBZXqbkH9gkjykDKkk2SGMD8nLn+Sn8fGpVUK/AB2/ihgkd1idAAAAAElFTkSu" +
        "QmCC";
    private static final String[] DATA = {HOME_NOR, HOME_SEL, FAXIAN_NOR, FAXIAN_SEL,
        MSG_NOR, MSG_SEL, CART_NOR, CART_SEL, MINE_NOR, MINE_SEL};
    private static final Bitmap[] CACHE = new Bitmap[10];

    private JdOfficialBitmaps() {}

    /** index: 0首页 1逛 2消息 3购物车 4我的；filled=选中态。 */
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
        // 官方画布墨迹近满幅，映射到 24 网格宽 18.9，与换前描摹同视觉大小
        float box = 18.9f * k;
        float scale = Math.min(box / bmp.getWidth(), box / bmp.getHeight());
        float dw = bmp.getWidth() * scale, dh = bmp.getHeight() * scale;
        float left = (24f * k - dw) / 2f, top = (24f * k - dh) / 2f;
        c.drawBitmap(bmp, null, new RectF(left, top, left + dw, top + dh), bp);
    }
}
