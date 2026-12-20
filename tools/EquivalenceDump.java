package com.hoverbar.app;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 图标表等价性枚举：把「包名 × 格子数 × 下标 × 标签」全空间的
 * HostIcons.kindOf 与 NativeAssets 槽位/资源结果全部打出来。
 * 搬家前跑一遍存基线，搬家后跑一遍逐行 diff，必须零差异。
 *
 * 用反射调 NativeAssets 的私有 slotFor/setOf：只读纯逻辑，不碰 Android 运行时。
 * 迁移后 NativeAssets 内部改问 adapter，本工具仍只依赖 kindOf/slotFor/setOf 三个入口；
 * 若迁移后这三个入口签名变化，同步改这里的反射目标，枚举空间保持不变。
 */
public final class EquivalenceDump {

    private static final String[] PKGS = {
            "com.tencent.mm", "com.tencent.mobileqq", "com.google.android.youtube",
            "com.xingin.xhs", "com.taobao.idlefish", "com.taobao.taobao",
            "com.xunmeng.pinduoduo", "com.shizhuang.duapp", "com.baidu.tieba",
            "com.alicloud.databox", "com.tencent.gamereva", "com.dragon.read",
            "com.ss.android.ugc.aweme", "com.smile.gifmaker", "com.jingdong.app.mall",
            "com.sinovatech.unicom.ui", "com.ct.client", "com.immomo.momo",
            "com.example.unknown", "", null,
    };

    private static final String[] LABELS = {
            // 各家真实标签
            "首页", "文件", "相册", "我的", "得物", "购买", "社区", "我",
            "朋友", "发布", "消息", "书城", "书架", "短剧", "逛", "购物车",
            "发现", "＋", "多多视频", "点我领券", "聊天", "个人中心",
            "逛逛", "我的淘宝", "服务", "商城", "游戏", "进吧", "小卖部",
            "热门", "市集", "闲鱼", "同城", "卖闲置", "Shorts", "订阅", "资料库",
            "聊天", "通讯录", "频道", "联系人", "动态", "赚钱", "会玩",
            // byText 关键词全集
            "购物袋", "买菜", "购物", "超市", "商店", "领券", "优惠", "卡券",
            "权益", "券", "微信", "探索", "广场", "精选", "贴吧", "私信", "会话",
            "好友", "媒体库", "通知", "提醒", "剧场", "追剧", "福利", "金币",
            "红包", "领钱", "奖励", "任务", "热搜", "热榜", "直播", "开播",
            "视频", "推荐", "放映", "影视", "搜索", "创作", "拍摄", "发帖",
            "关注", "榜单", "排行", "资讯", "网盘", "云盘", "照片", "图片",
            "云游戏", "听书", "书店", "小说", "分类", "全部", "宫格", "账号",
            "个人主页", "好物", "主页",
            // 英文与边界
            "home", "cart", "shop", "store", "contacts", "messages", "chat",
            "chats", "inbox", "friends", "following", "subscriptions", "subscribe",
            "library", "notifications", "reels", "video", "search", "create",
            "post", "sell", "me", "profile", "you", "account", "discover",
            "explore", "direct", "shorts",
            "", " ", "1", "2", "5", "+", "我的购物车", "我的淘宝", "消息通知",
            "首页推荐", "视频购物", "关注动态", null,
    };

    public static void main(String[] args) throws Exception {
        Method slotFor = NativeAssets.class.getDeclaredMethod("slotFor", String.class, int.class, int.class);
        slotFor.setAccessible(true);
        Method setOf = NativeAssets.class.getDeclaredMethod("setOf", String.class);
        setOf.setAccessible(true);

        List<String> labels = new ArrayList<>(new LinkedHashSet<>(Arrays.asList(LABELS)));
        StringBuilder out = new StringBuilder();
        out.append("# pkg|count|index|label|kind|slot|lineId|fillId|has\n");

        for (String pkg : PKGS) {
            Object set = setOf.invoke(null, pkg);
            int[] lineIds = null;
            int[] fillIds = null;
            if (set != null) {
                Field lf = set.getClass().getDeclaredField("line");
                Field ff = set.getClass().getDeclaredField("fill");
                lf.setAccessible(true);
                ff.setAccessible(true);
                lineIds = (int[]) lf.get(set);
                fillIds = (int[]) ff.get(set);
            }
            boolean has = NativeAssets.has(pkg);
            for (int count = 1; count <= 7; count++) {
                for (int index = -1; index <= count; index++) {
                    int slot = (Integer) slotFor.invoke(null, pkg, count, index);
                    int lineId = (lineIds != null && slot >= 0 && slot < lineIds.length) ? lineIds[slot] : -1;
                    int fillId = (fillIds != null && slot >= 0 && slot < fillIds.length) ? fillIds[slot] : -1;
                    for (String label : labels) {
                        String kind;
                        try {
                            kind = String.valueOf(HostIcons.kindOf(pkg, label, index, count));
                        } catch (Throwable t) {
                            kind = "CRASH";
                        }
                        out.append(pkg).append('|').append(count).append('|').append(index)
                                .append('|').append(label).append('|').append(kind)
                                .append('|').append(slot).append('|').append(lineId)
                                .append('|').append(fillId).append('|').append(has ? 1 : 0)
                                .append('\n');
                    }
                }
            }
        }
        System.out.print(out);
    }
}
