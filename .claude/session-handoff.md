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

## أُنجز في v0.2.0
- QR حقيقي (qr_flutter) · نفق VPN للمستقبل (hev.sockstun.TProxyService) · فرض الطرد/الحد في البروكسي (Policy) · NetworkCallback + إعادة إنشاء المجموعة · واجهة المستقبل.

## مفتوح / التالي
1. **اختبار على جهازين** (الوحيد المتبقّي للتحقق): تشغيل المشاركة والاستقبال فعلياً سامسونج↔آيفون/أندرويد وضبط ما يظهر.
2. إضافة أسرار التوقيع (KEYSTORE_BASE64/…) لتفعيل النشر الموقّع + التحديث داخل التطبيق.
3. مميزات مقتبسة مخطّطة: غرفة انتظار، صلاحيات ضيوف زمنية، طبيب شبكة، رسوم استهلاك 7 أيام.
4. (لاحقاً) ربط الدخول على الخادم + «اليوزر الدائم».
5. ثانوي: معرض اللقطات (workflow Kotlin لا ينطبق على Flutter)، وفشل Update code index.

## ملاحظات بناء
- `android/ios` يولّدهما bootstrap في الـCI (لا محلياً). المحرك يُنسخ للحزمة عبر bootstrap.
- اختبارات القشرة تحتاج عرضاً طويلاً (العناصر في ListView)؛ التبويبات تستخدم pumpAndSettle.
- لوحة التباين `test/brand_contrast_test.dart` تمرّ (ألوان BrandConfig محسوبة).
