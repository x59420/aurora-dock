package com.hoverbar.app.apps;

import com.hoverbar.app.apps.wechat.WechatAdapter;
import com.hoverbar.app.apps.qq.QqAdapter;
import com.hoverbar.app.apps.youtube.YoutubeAdapter;
import com.hoverbar.app.apps.xhs.XhsAdapter;
import com.hoverbar.app.apps.xianyu.XianyuAdapter;
import com.hoverbar.app.apps.taobao.TaobaoAdapter;
import com.hoverbar.app.apps.pdd.PddAdapter;
import com.hoverbar.app.apps.dewu.DewuAdapter;
import com.hoverbar.app.apps.tieba.TiebaAdapter;
import com.hoverbar.app.apps.aliyun.AliyunAdapter;
import com.hoverbar.app.apps.tencentpioneer.TxfAdapter;
import com.hoverbar.app.apps.fanqie.FanqieAdapter;
import com.hoverbar.app.apps.douyin.DouyinAdapter;
import com.hoverbar.app.apps.kuaishou.KuaishouAdapter;
import com.hoverbar.app.apps.jd.JdAdapter;
import com.hoverbar.app.apps.unicom.UnicomAdapter;
import com.hoverbar.app.apps.telecom.TelecomAdapter;
import com.hoverbar.app.apps.momo.MomoAdapter;
import com.hoverbar.app.apps.instagram.InstagramAdapter;
import com.hoverbar.app.apps.simu.SimuAdapter;
import com.hoverbar.app.apps.alipay.AlipayAdapter;
import com.hoverbar.app.apps.muse.MuseAdapter;

/**
 * 宿主登记表（0.2.0）：包名 → Adapter。
 *
 * 唯一的一份清单：作用域、设置页、注入放行、日志短名全部从它来。
 * 加一家 = apps/ 下建一个包（Assets / Pages / Sweep / Adapter）+ 这里加一行。
 */
public final class HostRegistry {

    private HostRegistry() {}

    private static final WechatAdapter Wechat = new WechatAdapter();
    private static final QqAdapter Qq = new QqAdapter();
    private static final YoutubeAdapter Youtube = new YoutubeAdapter();
    private static final XhsAdapter Xhs = new XhsAdapter();
    private static final XianyuAdapter Xianyu = new XianyuAdapter();
    private static final TaobaoAdapter Taobao = new TaobaoAdapter();
    private static final PddAdapter Pdd = new PddAdapter();
    private static final DewuAdapter Dewu = new DewuAdapter();
    private static final TiebaAdapter Tieba = new TiebaAdapter();
    private static final AliyunAdapter Aliyun = new AliyunAdapter();
    private static final TxfAdapter Txf = new TxfAdapter();
    private static final FanqieAdapter Fanqie = new FanqieAdapter();
    private static final DouyinAdapter Douyin = new DouyinAdapter();
    private static final KuaishouAdapter Kuaishou = new KuaishouAdapter();
    private static final JdAdapter Jd = new JdAdapter();
    private static final UnicomAdapter Unicom = new UnicomAdapter();
    private static final TelecomAdapter Telecom = new TelecomAdapter();
    private static final MomoAdapter Momo = new MomoAdapter();
    private static final InstagramAdapter Instagram = new InstagramAdapter();
    private static final SimuAdapter Simu = new SimuAdapter();
    private static final AlipayAdapter Alipay = new AlipayAdapter();
    private static final MuseAdapter Muse = new MuseAdapter();

    private static final HostAdapter[] ALL = {
            Wechat,
            Qq,
            Youtube,
            Xhs,
            Xianyu,
            Taobao,
            Pdd,
            Dewu,
            Tieba,
            Aliyun,
            Txf,
            Fanqie,
            Douyin,
            Kuaishou,
            Jd,
            Unicom,
            Telecom,
            Momo,
            Instagram,
            Simu,
            Alipay,
            Muse,
    };

    public static HostAdapter[] all() {
        return ALL.clone();
    }

    public static HostAdapter of(String pkg) {
        if (pkg != null) {
            for (HostAdapter p : ALL) if (p.pkg().equals(pkg)) return p;
        }
        return UNKNOWN;
    }

    /**
     * 不在清单里的包（模块自己 com.hoverbar.app 等）：全默认值的空适配器，
     * 只为门面问询不空指针（SettingsSync 在模块进程里按自己包名问过）。
     * 它不是一家宿主：不进设置页 / 作用域，入口只对登记的 21 家装载，
     * 任何宿主逻辑都不会跑到它身上。
     */
    private static final HostAdapter UNKNOWN = new HostAdapter() {
        @Override public String pkg() { return ""; }
        @Override public String label() { return ""; }
    };
}
