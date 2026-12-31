# Film 400

Android 胶片相机与本地暗房。可以拍摄 JPEG 和 DNG，在灯箱里调整同一张底片，导出带日期和署名的照片。

**v1.1.1** · Android 10 及以上 · Java / Camera2 / OpenGL ES 3 · `studio.film400`

[使用指南](docs/guide.md) · [构建和测试](docs/testing.md) · [第三方组件](docs/dependencies.md)

## 快速开始

使用 JDK 17 和 Android SDK 35，安装 Build Tools 35.0.0。在 Android Studio 中打开仓库根目录，或设置 `ANDROID_HOME` 后运行以下命令。

```sh
./gradlew :app:assembleDebug
./checks/run.sh
```

Windows 下用 `gradlew.bat :app:assembleDebug` 构建。调试包位于 `app/build/outputs/apk/debug/app-debug.apk`。算法测试只需 Bash 和 JDK。

项目随附四种架构的 RAW 解码库，常规构建无需 NDK。签名密钥单独保管。自行构建的调试包通常不能覆盖已分发的测试包，卸载前请先备份灯箱。

## 功能

- **拍摄**　实时 LUT 预览、曝光拨轮、变焦、白平衡、人脸优先测光和 RAW + JPEG 双存。可用功能取决于手机的 Camera2 能力。
- **冲洗**　七款内置配方、批量导入 3D LUT、肤色、高光、颗粒、柔光和暗角。每张照片单独保存调整记录。
- **灯箱**　照片与 RAW 导入、收藏、接触印样、回收站和本地 ZIP 备份。
- **输出**　JPEG、HEIF、16 位 TIFF 和原片导出。胶片边框支持纯黑底色、连续圆角、日期和自定义文字。

应用只申请相机权限，文件导入和备份通过系统文件选择器完成。运行时无需联网。

## 代码导航

应用代码在 [studio.film400](app/src/main/java/studio/film400) 下。按功能查找入口时可从下表开始。

| 功能 | 入口 |
| --- | --- |
| 相机与取景 | `Main`、`CameraPanel`、`Finder`、`Dial` |
| RAW 采集与解码 | `RawPair`、`Raw`、`Bayer`、`CameraFile`、[JNI 桥接](native/bridge.cpp) |
| 胶片调色 | `Negative`、`Grade`、`Emulsion`、`Optical`、`Lut` |
| 配方和滤镜库 | `Recipe`、`Styles`、`Creative`、`LookPicker` |
| 灯箱与本地存储 | `Table`、`Roll`、`Wheel`、`Favorites`、`Backup` |
| 边框和编码 | `FilmFrame`、`Superellipse`、`Imprint`、`Publish`、`Wide`、`Tiff16`、`Planar420` |

[资源](app/src/main/assets) · [回归测试](checks) · [原生构建](native)
