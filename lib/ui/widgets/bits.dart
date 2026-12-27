import 'package:material_ui/material_ui.dart';

/// يعزل النص (أرقام/معرّفات) اتجاهياً LTR داخل سياق عربي RTL.
class Ltr extends StatelessWidget {
  const Ltr(this.text, {super.key, this.style});
  final String text;
  final TextStyle? style;

  @override
  Widget build(BuildContext context) =>
      Directionality(textDirection: TextDirection.ltr, child: Text(text, style: style));
}

/// رمز QR للعرض (نمط ثابت من نص المحتوى + مربّعات الزوايا). يُستبدل برمز حقيقي قابل للمسح
/// عند ربط المحرك ببيانات الشبكة الفعلية. أبيض الخلفية ليُمسح بالكاميرا.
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
      child: CustomPaint(painter: _QrPainter(data), size: Size.square(size)),
    );
  }
}

class _QrPainter extends CustomPainter {
  _QrPainter(this.data);
  final String data;

  @override
  void paint(Canvas canvas, Size size) {
    const n = 21;
    final cell = size.width / n;
    final dark = Paint()..color = const Color(0xFF111316);
    int seed = 0;
    for (final r in data.codeUnits) {
      seed = (seed * 131 + r) & 0x7fffffff;
    }
    int rnd() {
      seed = (seed * 1103515245 + 12345) & 0x7fffffff;
      return seed;
    }

    bool inFinder(int x, int y) {
      bool f(int ox, int oy) => x >= ox && x < ox + 7 && y >= oy && y < oy + 7;
      return f(0, 0) || f(n - 7, 0) || f(0, n - 7);
    }

    for (var y = 0; y < n; y++) {
      for (var x = 0; x < n; x++) {
        if (inFinder(x, y)) continue;
        if (rnd() % 100 < 48) {
          canvas.drawRect(Rect.fromLTWH(x * cell, y * cell, cell, cell), dark);
        }
      }
    }
    void finder(int ox, int oy) {
      canvas.drawRect(Rect.fromLTWH(ox * cell, oy * cell, 7 * cell, 7 * cell), dark);
      canvas.drawRect(
          Rect.fromLTWH((ox + 1) * cell, (oy + 1) * cell, 5 * cell, 5 * cell),
          Paint()..color = const Color(0xFFFFFFFF));
      canvas.drawRect(Rect.fromLTWH((ox + 2) * cell, (oy + 2) * cell, 3 * cell, 3 * cell), dark);
    }

    finder(0, 0);
    finder(n - 7, 0);
    finder(0, n - 7);
  }

  @override
  bool shouldRepaint(_QrPainter old) => old.data != data;
}
