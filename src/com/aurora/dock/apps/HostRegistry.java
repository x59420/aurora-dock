package com.aurora.dock.apps;

import com.aurora.dock.apps.wechat.WechatAdapter;
import com.aurora.dock.apps.qq.QqAdapter;
import com.aurora.dock.apps.youtube.YoutubeAdapter;
import com.aurora.dock.apps.xhs.XhsAdapter;
import com.aurora.dock.apps.xianyu.XianyuAdapter;
import com.aurora.dock.apps.taobao.TaobaoAdapter;
import com.aurora.dock.apps.pdd.PddAdapter;
import com.aurora.dock.apps.dewu.DewuAdapter;
import com.aurora.dock.apps.tieba.TiebaAdapter;
import com.aurora.dock.apps.aliyun.AliyunAdapter;
import com.aurora.dock.apps.tencentpioneer.TxfAdapter;
import com.aurora.dock.apps.fanqie.FanqieAdapter;
import com.aurora.dock.apps.douyin.DouyinAdapter;
import com.aurora.dock.apps.kuaishou.KuaishouAdapter;
import com.aurora.dock.apps.jd.JdAdapter;
import com.aurora.dock.apps.unicom.UnicomAdapter;
import com.aurora.dock.apps.telecom.TelecomAdapter;
import com.aurora.dock.apps.momo.MomoAdapter;
import com.aurora.dock.apps.spotify.SpotifyAdapter;
import com.aurora.dock.apps.x.XAdapter;
import com.aurora.dock.apps.github.GithubAdapter;
import com.aurora.dock.apps.threads.ThreadsAdapter;
import com.aurora.dock.apps.googleplay.GooglePlayAdapter;
import com.aurora.dock.apps.chatgpt.ChatgptAdapter;
import com.aurora.dock.apps.muse.MuseAdapter;
import com.aurora.dock.apps.instagram.InstagramAdapter;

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
    private static final SpotifyAdapter Spotify = new SpotifyAdapter();
    private static final XAdapter X = new XAdapter();
    private static final GithubAdapter Github = new GithubAdapter();
    private static final ThreadsAdapter Threads = new ThreadsAdapter();
    private static final GooglePlayAdapter GooglePlay = new GooglePlayAdapter();
    private static final ChatgptAdapter Chatgpt = new ChatgptAdapter();
    private static final MuseAdapter Muse = new MuseAdapter();
    private static final InstagramAdapter Instagram = new InstagramAdapter();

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
            Spotify,
            X,
            Github,
            Threads,
            GooglePlay,
            Chatgpt,
            Muse,
            Instagram,
    };

    public static HostAdapter[] all() {
        return ALL.clone();
    }

    public static HostAdapter of(String pkg) {
        if (pkg != null) {
            for (HostAdapter p : ALL) if (p.pkg().equals(pkg)) return p;
        }
        return GENERIC;
    }

    /** 不在清单里的包：按一个普通宿主处理（不会出现在设置页 / 作用域里）。 */
    private static final HostAdapter GENERIC = new HostAdapter() {
        @Override public String pkg() { return ""; }
        @Override public String label() { return ""; }
    };
}
