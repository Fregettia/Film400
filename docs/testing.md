# 构建和测试

## Android 应用

使用 JDK 17、Android SDK Platform 35、Build Tools 35.0.0。项目固定使用 Android Gradle Plugin 8.7.3 和 Gradle 8.9。首次构建需要获取 Gradle 和构建插件。

```sh
./gradlew :app:assembleDebug
```

本机 SDK 路径由 `ANDROID_HOME` 或根目录下的 `local.properties` 提供。调试包输出到 `app/build/outputs/apk/debug/app-debug.apk`。

## 算法回归

```sh
./checks/run.sh
```

脚本使用临时目录编译独立的 Java 类，为每个 `checks/*Test.java` 开启断言，不需要连接手机。测试覆盖预览方向和镜像、变焦与曝光、DNG 解析、LUT 插值、胶片效果、超椭圆边框、YUV 数据布局和 TIFF 输出。

## 可选的原生库构建

使用 Android NDK r27d，设置 `ANDROID_NDK_HOME` 指向 NDK 安装目录。运行前确认工作区中没有需要保留的本地原生库改动。

```sh
./native/build.sh
```

脚本解压仓库内的 LibRaw 源码，编译 JNI 桥接和解码器，更新 `app/src/main/jniLibs` 下的 arm64-v8a、armeabi-v7a、x86 和 x86_64 库。中间文件位于 `native/build`，也可用 `BUILD` 指定其他目录。

## 验证记录

已使用 Android 15 模拟器检查覆盖安装、前后取景、RAW + JPEG 双存、仅灯箱保存、DNG 导入、曝光拨轮、JPEG / HEIF / TIFF 导出、接触印样和 ZIP 备份。实际手机的相机方向、闪光灯、镜头切换和 RAW 兼容性仍需实机确认。桌面小组件已检查系统注册，未测试各厂商桌面显示。

v1.1.1 在 Android 15 模拟器上使用同一张 DNG 导出了带边框的 JPEG、HEIF、16 位 TIFF 和无边框 JPEG。带框尺寸为 3422 × 4442，无框为 3060 × 4080。
