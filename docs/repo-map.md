# خريطة المستودع — Share-Net (كرت نت)

تطبيق **Kotlin native + WebView** خفيف (~2 م.ب) لمشاركة الإنترنت بلا روت (أندرويد + آيفون عبر QR). الواجهة HTML واحدة داخل WebView، والمحرك Kotlin، والجسر JavaScriptInterface. (نسخة Flutter محفوظة في فرع `flutter-version` للرجوع.)

## الواجهة (WebView)
- `app/src/main/assets/index.html` — كل الواجهة بهوية الكرت (RTL، Changa من asset، كهرماني/فحمي). 3 تبويبات: الرئيسية/الأجهزة/الإعدادات، وضع مرسل/مستقبل، QR حقيقي للآيفون + رابط PAC.
- `app/src/main/assets/qrcode.js` — qrcode-generator (أوفلاين، يرسم QR فعلياً).
- `app/src/main/assets/fonts/Changa.ttf` — الخط العربي.
- يتصل بالمحرك عبر `window.AndroidBridge`: `state()` استطلاع كل ثانية + `window.__onState(json)` دفع من المحرك.

## المحرك (Kotlin) — `app/src/main/java/com/devsaged/sharenet/`
- `MainActivity.kt` — WebView + أذونات التشغيل + تحضير VpnService + addJavascriptInterface.
- `WebBridge.kt` — `@JavascriptInterface`: start/stop/save/kick/limit/recvStart/recvStop/openWifiSettings/state، ويدفع الحالة لـJS.
- `WifiDirect.kt` — مجموعة Wi‑Fi Direct للمرسل (SSID/كلمة سر مخصّصة API29+).
- `HttpProxy.kt` (8080) · `SocksProxy.kt` (1080) · `PacServer.kt` (8083، PAC+بوابة).
- `RelayService.kt` — خدمة أمامية تدير الكل + `object EngineState` + إعادة اتصال كل ثانية + عدّاد استهلاك.
- `Policy.kt` — طرد/تحديد سرعة مفروض داخل البروكسي (block set + throttle لكل IP).

## نفق VPN للمستقبل — `app/src/main/java/hev/sockstun/`
- `TProxyService.kt` — VpnService يبني tun (mtu 8500، 198.18.0.1) ويشغّل `TProxyStartService`.
- `app/src/main/jniLibs/` — libhev-socks5-tunnel (MIT) لـarm64 + armv7.

## البناء
- `.github/workflows/build.yml` — JDK17 → SDK35 → Gradle 8.11.1 → `assembleRelease` → توقيع من أسرار GitHub → APK لكل ABI + SHA256SUMS → Release على main.
- `app/build.gradle.kts` — applicationId `com.devsaged.sharenet`، minSdk 26/target 35، splits arm64+armv7، توقيع من env (SIGNING_*).
- التوقيع من أسرار GitHub فقط (keystore خارج المستودع). `docs/releases/vX.Y.Z.md` ملاحظات الإصدار.

## التوثيق
- `docs/analysis/` تحليل الـAPK الأصلي + المنافسين + آلية الآيفون + المواصفة. `DESIGN.md` هوية الكرت.

## يحتاج
- 4 أسرار GitHub يدوياً (KEYSTORE_BASE64, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS, SIGNING_KEY_PASSWORD) من `sharenet-signing.zip`.
- اختبار فعلي على جهازين (مرسل↔مستقبل).

## Solved bugs
- حجم Flutter 49 م.ب — حُلّ بالتحويل إلى WebView native (~2 م.ب).
- تسمية APK مكررة `.apk.apk` في CI — حُلّت بـregex ABI صحيح.
