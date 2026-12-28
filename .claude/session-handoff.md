# Session handoff — Share-Net (كرت نت)

## الحالة الآن
- التطبيق **Kotlin native + WebView** خفيف. آخر CI على `feature/webview-lite` نجح، والـAPK: arm64 ≈ 2.0 م.ب، armv7 ≈ 1.9 م.ب (كان Flutter 49 م.ب).
- main يحمل الآن نسخة WebView (بعد التبديل). نسخة Flutter محفوظة في فرع `flutter-version`.
- الإصدار 0.3.0 (versionCode 3).

## القرارات
- تراجُع عن Flutter إلى WebView خفيف بطلب ساجد («الأخفّ مثل الأصلي»).
- الدخول مؤجّل (التطبيق مفتوح). المحرك منقول من مواصفة الأصلي + نفس libhev-socks5-tunnel (MIT).
- keystore خارج المستودع — أسرار GitHub فقط. سُلّم لساجد في `sharenet-signing.zip`.

## مفتوح / التالي
- **ساجد**: أضف 4 أسرار GitHub يدوياً (KEYSTORE_BASE64, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS, SIGNING_KEY_PASSWORD) من `sharenet-signing.zip` ليخرج APK موقّع في الإصدارات.
- **ساجد**: اختبار فعلي على جهازين (سامسونج مرسل ↔ آيفون/أندرويد مستقبل): تشغيل المشاركة، مسح QR من الآيفون، قياس الثبات والسرعة.
- تطوير لاحق معروض ولم يُنفّذ: منفذ smali أمين للمحرك الأصلي لأقصى تطابق؛ ميزات مقتبسة (غرفة انتظار، تذاكر ضيوف، طبيب شبكة، رسوم استهلاك)؛ دخول/يوزر دائم على الخادم.

## أوامر
- بناء: `gradle assembleRelease` (CI: JDK17 + SDK35 + Gradle 8.11.1).
- الواجهة كلها في `app/src/main/assets/index.html`.
