# 死代码清理清单（2026-12-23，0.2.75）

> 2026-12-25 复核：下表 38 个文件里 **37 个已经删掉**（旧版落的），文档没同步。
> `CreditsActivity.java` 仍在用（AndroidManifest / SettingsHost / GlassDockMiuix），没删。
> 重新扫当前全仓：零引用 .java 只剩 `tools/EquivalenceDump.java`（离线工具）。

扫法：全仓 616 个 .java 逐文件取标识符集合，类名只在自己那一个文件里出现 → 没有任何别的源码引用它。
字符串/反射里写了类名同样计入，所以「只在自己文件出现」= 连反射都没有。

共 38 个：

| 家 | 个数 |
|---|---|
| wechat | 6 |
| qq | 5 |
| jd | 2 |
| telecom | 2 |
| momo | 2 |
| alipay | 2 |
| simu | 2 |
| xhs | 2 |
| dewu | 2 |
| aliyun | 2 |
| unicom | 2 |
| tencentpioneer | 2 |
| 平台层 | 1 |
| pdd | 1 |
| tieba | 1 |
| kuaishou | 1 |
| xianyu | 1 |
| taobao | 1 |
| instagram | 1 |

## 明细

- `CreditsActivity.java`
- `apps/alipay/AlipayChromeKit.java`
- `apps/alipay/AlipayDexContract.java`
- `apps/aliyun/AliyunChromeKit.java`
- `apps/aliyun/AliyunDexContract.java`
- `apps/dewu/DewuChromeKit.java`
- `apps/dewu/DewuDexContract.java`
- `apps/instagram/InstagramChromeKit.java`
- `apps/jd/JdChromeKit.java`
- `apps/jd/JdDexContract.java`
- `apps/kuaishou/KuaishouChromeKit.java`
- `apps/momo/MomoChromeKit.java`
- `apps/momo/MomoDexContract.java`
- `apps/pdd/PddDexContract.java`
- `apps/qq/QqChromeKit.java`
- `apps/qq/QqDexContract.java`
- `apps/qq/QqDockIcons.java`
- `apps/qq/QqLiquidTabPort.java`
- `apps/qq/QqSurfaceVideoSampler.java`
- `apps/simu/SimuChromeKit.java`
- `apps/simu/SimuDexContract.java`
- `apps/taobao/TaobaoDexContract.java`
- `apps/telecom/TelecomChromeKit.java`
- `apps/telecom/TelecomDexContract.java`
- `apps/tencentpioneer/TxfChromeKit.java`
- `apps/tencentpioneer/TxfDexContract.java`
- `apps/tieba/TiebaChromeKit.java`
- `apps/unicom/UnicomChromeKit.java`
- `apps/unicom/UnicomDexContract.java`
- `apps/wechat/WechatChromeKit.java`
- `apps/wechat/WechatDexContract.java`
- `apps/wechat/WechatDockIcons.java`
- `apps/wechat/WechatLayoutGuard.java`
- `apps/wechat/WechatLiquidTabPort.java`
- `apps/wechat/WechatSurfaceVideoSampler.java`
- `apps/xhs/XhsChromeKit.java`
- `apps/xhs/XhsDexContract.java`
- `apps/xianyu/XianyuDexContract.java`

## 处理方式

按用户要求：21 家全部换完钩子方式后再一次性删，删完 CI 编译通过才算数。
本版没删任何文件（这些里面有一部分是机制件复制的历史残留）。

