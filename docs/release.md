# Release APK

## 本地签名

仓库根目录使用本地 keystore（不入库）：

- `release.keystore`
- `keystore.properties`（storePassword / keyAlias / keyPassword）

两者已加入 `.gitignore`。当前 alias 为 `musicbox`，有效期 36500 天。

## 构建

```bash
JAVA_HOME=/usr/local/android-studio/jbr ./gradlew :app:assembleRelease
```

产物：

```text
app/build/outputs/apk/release/app-release.apk
```

校验签名：

```bash
/home/yuan/Android/Sdk/build-tools/37.0.0/apksigner verify --print-certs \
  app/build/outputs/apk/release/app-release.apk
```

## 说明

- release 开启 `minifyEnabled` + `shrinkResources`，JNI / `VuLevel` 的 keep 规则在
  `app/proguard-rules.pro`。
- 如果没有 `keystore.properties`，release 会回退到 debug signing，仍然可安装，
  但不要用于正式分发。
- 换机器或 CI 时，把 `release.keystore` 和 `keystore.properties` 放到对应位置；
  或通过环境变量/CI secret 注入，不要提交密码。
- 由于 `applicationId` 已改为 `com.yuan.musicbox`，它与之前 debug/旧包不是同一个应用；
  升级时如需保留数据要先做迁移，或卸载旧包。
