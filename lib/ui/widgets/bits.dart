import 'package:material_ui/material_ui.dart';
import 'package:qr_flutter/qr_flutter.dart';

/// يعزل النص (أرقام/معرّفات) اتجاهياً LTR داخل سياق عربي RTL.
class Ltr extends StatelessWidget {
  const Ltr(this.text, {super.key, this.style});
  final String text;
  final TextStyle? style;

  @override
  Widget build(BuildContext context) =>
      Directionality(textDirection: TextDirection.ltr, child: Text(text, style: style));
}

/// رمز QR حقيقي قابل للمسح بالكاميرا، أبيض الخلفية داكن الوحدات.
class QrView extends StatelessWidget {
  const QrView(this.data, {super.key, this.size = 120});
  final String data;
  final double size;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: size,
      height: size,
      padding: EdgeInsets.all(size * 0.08),
      decoration: BoxDecoration(color: const Color(0xFFFFFFFF), borderRadius: BorderRadius.circular(10)),
      child: QrImageView(
        data: data,
        version: QrVersions.auto,
        gapless: true,
        backgroundColor: const Color(0xFFFFFFFF),
        eyeStyle: const QrEyeStyle(eyeShape: QrEyeShape.square, color: Color(0xFF111316)),
        dataModuleStyle: const QrDataModuleStyle(dataModuleShape: QrDataModuleShape.square, color: Color(0xFF111316)),
      ),
    );
  }
}
