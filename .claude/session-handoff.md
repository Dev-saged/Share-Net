# Share-Net — session handoff

## الحالة (2026-12-28)
- الأساس: Flutter (قالب Dev-saged)، الحزمة `com.devsaged.sharenet`، minSdk 26.
- main **أخضر**: يبني APK قابلاً للتثبيت (مفتاح مؤقّت حتى تُضاف أسرار التوقيع).
- الواجهة: اتجاه «الكرت» كاملة (رئيسية/أجهزة/إعدادات + ورقة الآيفون) ببيانات عرض + متحكّم.
- المحرك (Kotlin) في `native/android/engine/` يُدمج عبر `tools/bootstrap.py`:
  WifiDirect + HttpProxy(8080) + SocksProxy(1080) + PacServer(8083) + RelayService + EngineChannel.
- Dart ↔ المحرك عبر القناة (`sharenet/engine`/`sharenet/events`)؛ خارج الأندرويد يعمل بعيّنة عرض.
- الدخول/الترخيص: مؤجّل (التطبيق مفتوح). keystore خارج المستودع (أسرار GitHub).

## القرارات
- Flutter للواجهة + محرك Kotlin. اتجاه A «الكرت». اسم الحزمة com.devsaged.sharenet. الدخول مؤجّل.

## مفتوح / التالي
1. اختبار على جهازين: تشغيل المشاركة فعلياً (Wi‑Fi Direct + بروكسي) سامسونج→آيفون/أندرويد، وإصلاح ما يظهر.
2. تفعيل نفق VPN للمستقبل (TProxyService) باستخدام libhev-socks5-tunnel المرفقة في jniLibs.
3. QR حقيقي قابل للمسح (qr_flutter) ببيانات الشبكة الفعلية بدل العرض الحالي.
4. تعزيز kick/limit في البروكسي (تتبّع IP العميل)، وإعادة الاتصال عند فقدان الواي فاي.
5. إضافة أسرار التوقيع (KEYSTORE_BASE64/…) لتفعيل النشر الموقّع + التحديث داخل التطبيق.
6. (لاحقاً) ربط الدخول على الخادم + «اليوزر الدائم».

## ملاحظات بناء
- `android/ios` يولّدهما bootstrap في الـCI (لا محلياً). المحرك يُنسخ للحزمة عبر bootstrap.
- اختبارات القشرة تحتاج عرضاً طويلاً (العناصر في ListView)؛ التبويبات تستخدم pumpAndSettle.
- لوحة التباين `test/brand_contrast_test.dart` تمرّ (ألوان BrandConfig محسوبة).
