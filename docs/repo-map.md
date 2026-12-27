# خريطة المستودع — Share-Net

> المستودع بدأ فاضياً. الكود المصدري لم يُبنَ بعد. هذه الخريطة تُحدَّث مع كل مرحلة.

## الحالة الحالية
- `CLAUDE.md` — دليل المشروع وقواعده.
- `docs/PLAN.md` — خطة التطوير والمراحل والقرارات المفتوحة.
- `docs/analysis/01-current-apk.md` — تحليل كامل للـAPK الحالي (كرت نت 0.6.9-ct41).
- `docs/analysis/02-competitors.md` — NetShare + أفضل 5 مشاريع + جدول مقارنة + ما نقتبسه.
- `docs/analysis/03-iphone-qr-mechanism.md` — آلية الآيفون عبر QR + PAC + البوابة المحلية.
- `docs/analysis/04-ui-flow-spec.md` — المواصفة الكاملة (جسر + حالات + شاشات + منافذ + أخطاء) لإعادة البناء.

## المرجع (نسخة الانطلاق)
الـAPK الحالي `com.kh.wasl.relay 0.6.9-ct41` = المواصفة التي نعيد البناء منها.
النسخة الحالية: WebView (`assets/index.html`) + خدمات native + ترخيص Supabase + `recv.apk` مدمج.

## المخطط المستهدف (يُنشأ في مرحلة 2)
```
app/
  src/main/java/.../  ui (Compose) · vm (ViewModel) · repo · data · service · relay · proxy · auth · qr
  src/main/res/       الثيم · الأيقونات · الخطوط
  BrandConfig.kt      الاسم/الألوان/الخطوط/الوحدات/الترخيص
.github/workflows/build.yml   بناء/توقيع/نشر ABI متعدد + SHA256SUMS
docs/                التوثيق + releases/
```

## ملاحظات
- لا توجد ملفات كود بعد؛ أول كود يأتي بعد اختيار اتجاه الواجهة (مرحلة 1).
