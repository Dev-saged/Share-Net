import 'package:material_ui/material_ui.dart';

import '../../config/app_theme.dart';
import '../../engine/share_state.dart';
import '../widgets/bits.dart';

/// ورقة سفلية: خطوتان لتشغيل الإنترنت على الآيفون عبر QR + بروكسي PAC.
Future<void> showIphoneSheet(BuildContext context, ShareState s) {
  return showModalBottomSheet<void>(
    context: context,
    isScrollControlled: true,
    backgroundColor: Theme.of(context).scaffoldBackgroundColor,
    shape: const RoundedRectangleBorder(borderRadius: BorderRadius.vertical(top: Radius.circular(22))),
    builder: (context) {
      final b = context.brand;
      Widget step(int n, String title, String body, String qrData, String caption) => Container(
            margin: const EdgeInsets.only(bottom: 12),
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(color: b.card, borderRadius: BorderRadius.circular(16), border: Border.all(color: b.line)),
            child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Column(children: [
                QrView(qrData, size: 92),
                const SizedBox(height: 6),
                Text(caption, style: TextStyle(fontSize: 11, color: b.mute)),
              ]),
              const SizedBox(width: 14),
              Expanded(
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Row(children: [
                    Container(
                      width: 22,
                      height: 22,
                      alignment: Alignment.center,
                      decoration: BoxDecoration(color: b.accent, borderRadius: BorderRadius.circular(7)),
                      child: Ltr('$n', style: const TextStyle(fontSize: 13, fontWeight: FontWeight.w700, color: Color(0xFF15171C))),
                    ),
                    const SizedBox(width: 8),
                    Expanded(child: Text(title, style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700, color: b.ink))),
                  ]),
                  const SizedBox(height: 6),
                  Text(body, style: TextStyle(fontSize: 13, height: 1.6, color: b.mute)),
                ]),
              ),
            ]),
          );
      return SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 10, 16, 16),
          child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            Center(child: Container(width: 40, height: 4, decoration: BoxDecoration(color: b.line, borderRadius: BorderRadius.circular(2)))),
            const SizedBox(height: 14),
            Text('مشاركة الإنترنت للآيفون', style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700, color: b.ink)),
            const SizedBox(height: 2),
            Text('بدون تثبيت تطبيق — صوّر وتوصّل.', style: TextStyle(fontSize: 13, color: b.mute)),
            const SizedBox(height: 14),
            step(1, 'انضمّ للشبكة', 'بكاميرا الآيفون صوّر هذا الرمز ليتصل بشبكة «${s.ssid}» مباشرة.', s.wifiQr, 'شبكة الواي فاي'),
            step(2, 'اضبط البروكسي', 'افتح الرابط ثم Settings ← Wi‑Fi ← (i) ← Configure Proxy ← Automatic، والصق رابط الإعداد.', s.pacUrl, 'إعداد PAC'),
            Container(
              padding: const EdgeInsets.all(12),
              decoration: BoxDecoration(color: b.accent.withValues(alpha: 0.12), borderRadius: BorderRadius.circular(14)),
              child: Row(children: [
                Expanded(child: Ltr(s.pacUrl, style: TextStyle(fontSize: 13, color: b.ink))),
              ]),
            ),
            const SizedBox(height: 10),
            Text('يدعم التصفّح والرسائل. المكالمات والألعاب غير مضمونة عبر البروكسي.',
                style: TextStyle(fontSize: 12, color: b.mute)),
          ]),
        ),
      );
    },
  );
}
