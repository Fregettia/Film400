# 第三方组件与资源

| 组件 | 仓库中的文件 | 用途与声明 |
| --- | --- | --- |
| LibRaw 0.22.3 | [上游源码包](../native/LibRaw-0.22.3.tar.gz) · [预编译库](../app/src/main/jniLibs) | 相机 RAW 解码。[CDDL](../app/src/main/assets/notices/LICENSE.CDDL) · [版权声明](../app/src/main/assets/notices/COPYRIGHT) |
| AndroidX HeifWriter 1.2.0 | [本地 JAR](../app/libs/heifwriter-1.2.0.jar) | HEIF 编码。[Apache License 2.0](../app/src/main/assets/notices/heifwriter-LICENSE.txt) |
| Ying Wang 的 filmic | [XPan 和 Chrome 色表](../app/src/main/assets/looks) | 第三方风格模拟。[来源版本](https://github.com/yingwang/filmic/tree/219e30356cc80ae90e98d78be2af5da149d49116) · [MIT 许可](../app/src/main/assets/notices/filmic-LICENSE.txt) |
| sRGB IEC61966-2.1 | [ICC 文件](../app/src/main/assets/sRGB.icc) | 嵌入 TIFF 输出的颜色配置文件 |
| Gradle 8.9 | [Wrapper](../gradle/wrapper) | 版本、下载地址和分发包校验值由 wrapper 配置固定 |

内置 Film 400 配方使用 5500 K 参考色卡拟合的 [V3 GrayFit LUT](../app/src/main/assets/film.cube)。雪原、蜜糖、霓虹和银盐由 [Creative.java](../app/src/main/java/studio/film400/Creative.java) 生成。
