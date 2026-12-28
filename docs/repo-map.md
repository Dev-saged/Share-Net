# خريطة المستودع — Share-Net (كرت نت)

تطبيق Flutter لمشاركة الإنترنت بلا روت (أندرويد + آيفون عبر QR). المحرك native Kotlin عبر channels.

## البنية
- `lib/main.dart` · `lib/app.dart` — الإقلاع + MaterialApp (RTL، ثيم فاتح/داكن، SystemBarsFrame).
- `lib/config/brand_config.dart` — الهوية الوحيدة (الاسم/ألوان OKLCH اتجاه الكرت/خط Changa/المستودع).
- `lib/config/app_theme.dart` · `oklch.dart` — الثيم وتحويل OKLCH + تباين.
- `lib/engine/share_state.dart` — ShareController + ShareState (يربط المحرك عبر القناة، تراجع لعيّنة عرض خارج الأندرويد).
- `lib/ui/shell/app_shell.dart` — 3 تبويبات: الرئيسية/الأجهزة/الإعدادات.
- `lib/ui/screens/` — home_screen (بطل الكرت + QR آيفون) · devices_screen · settings_screen · iphone_sheet.
- `lib/ui/widgets/bits.dart` — Ltr (عزل الأرقام) + QrView (عرض؛ يُستبدل بـQR حقيقي).
- `lib/ui/icons/app_icons.dart` — أيقونات مرسومة يدوياً. `lib/ui/motion/` — طقم الحركة. `lib/ui/system_bars.dart` — أشرطة النظام.
- `lib/update/` — نظام التحديث داخل التطبيق (من القالب).

## المحرك الأصلي (Kotlin) — `native/android/`
- `engine/WifiDirect.kt` — مجموعة Wi‑Fi Direct للمرسل.
- `engine/HttpProxy.kt` (8080) · `engine/SocksProxy.kt` (1080) · `engine/PacServer.kt` (8083، PAC+بوابة).
- `engine/RelayService.kt` — خدمة أمامية تدير الكل + تبثّ الحالة. `engine/EngineChannel.kt` — جسر Dart.
- `MainActivity.kt` (يسجّل UpdateChannel + EngineChannel) · `UpdateChannel.kt`.
- `jniLibs/` — libhev-socks5-tunnel (MIT) لنفق المستقبل لاحقاً.
- `tools/bootstrap.py` يولّد android/ios ويَنسخ المحرك + jniLibs + يضيف الأذونات والخدمة وapplicationId.

## البناء
- `.github/workflows/build.yml` — bootstrap → launcher icons → analyze → test → توقيع (أسرار) → APK متعدد ABI → Release.
- التوقيع من أسرار GitHub (keystore خارج المستودع). `docs/releases/vX.Y.Z.md` ملاحظات الإصدار.

## التوثيق
- `docs/analysis/` تحليل الـAPK الأصلي + المنافسين + آلية الآيفون + المواصفة. `DESIGN.md` هوية الكرت.

## Solved bugs
- تجاوز التخطيط عند الخط 1.6× (شريحة الحالة/الأزرار) — حُلّ بـFlexible/ellipsis.
- مؤقّتات StaggeredEntrance في الاختبارات — pumpAndSettle.
