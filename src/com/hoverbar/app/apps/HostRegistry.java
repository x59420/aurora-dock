package com.hoverbar.app.apps;

import com.hoverbar.app.NativeBarDock;
import com.hoverbar.app.apps.wechat.WechatSpec;
import com.hoverbar.app.apps.qq.QqSpec;
import com.hoverbar.app.apps.youtube.YoutubeSpec;
import com.hoverbar.app.apps.xhs.XhsSpec;
import com.hoverbar.app.apps.xianyu.XianyuSpec;
import com.hoverbar.app.apps.taobao.TaobaoSpec;
import com.hoverbar.app.apps.pdd.PddSpec;
import com.hoverbar.app.apps.dewu.DewuSpec;
import com.hoverbar.app.apps.tieba.TiebaSpec;
import com.hoverbar.app.apps.aliyun.AliyunSpec;
import com.hoverbar.app.apps.tencentpioneer.TxfSpec;
import com.hoverbar.app.apps.fanqie.FanqieSpec;
import com.hoverbar.app.apps.douyin.DouyinSpec;
import com.hoverbar.app.apps.kuaishou.KuaishouSpec;
import com.hoverbar.app.apps.jd.JdSpec;
import com.hoverbar.app.apps.unicom.UnicomSpec;
import com.hoverbar.app.apps.momo.MomoSpec;
import com.hoverbar.app.apps.instagram.InstagramSpec;
import com.hoverbar.app.apps.simu.SimuSpec;
import com.hoverbar.app.apps.alipay.AlipaySpec;
import com.hoverbar.app.apps.muse.MuseSpec;
import com.hoverbar.app.apps.telecom.TelecomSpec;

/**
 * 宿主登记表：22 家规格清单。设置页、作用域、日志短名从这里来。
 * 每家差异只在自己的 Spec（锚点/几何），没有能力位表。
 */
public final class HostRegistry {

    private HostRegistry() {}

    private static final NativeBarDock.Spec[] ALL = {
            WechatSpec.INSTANCE,
            QqSpec.INSTANCE,
            YoutubeSpec.INSTANCE,
            XhsSpec.INSTANCE,
            XianyuSpec.INSTANCE,
            TaobaoSpec.INSTANCE,
            PddSpec.INSTANCE,
            DewuSpec.INSTANCE,
            TiebaSpec.INSTANCE,
            AliyunSpec.INSTANCE,
            TxfSpec.INSTANCE,
            FanqieSpec.INSTANCE,
            DouyinSpec.INSTANCE,
            KuaishouSpec.INSTANCE,
            JdSpec.INSTANCE,
            UnicomSpec.INSTANCE,
            MomoSpec.INSTANCE,
            InstagramSpec.INSTANCE,
            SimuSpec.INSTANCE,
            AlipaySpec.INSTANCE,
            TelecomSpec.INSTANCE,
            MuseSpec.INSTANCE,
    };

    public static NativeBarDock.Spec[] all() { return ALL.clone(); }

    public static NativeBarDock.Spec of(String pkg) {
        if (pkg != null) {
            for (NativeBarDock.Spec s : ALL) if (s.pkg().equals(pkg)) return s;
        }
        return UNKNOWN;
    }

    private static final NativeBarDock.Spec UNKNOWN = new NativeBarDock.Spec() {
        @Override public String pkg() { return ""; }
        @Override public String label() { return ""; }
        @Override public String anchorClass() { return null; }
        @Override public String anchorId() { return null; }
        @Override public int clusterDp() { return 0; }
        @Override public int liftDp() { return 0; }
        @Override public boolean collapseOnHide() { return false; }
    };
}
