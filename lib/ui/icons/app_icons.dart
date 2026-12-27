import 'package:material_ui/material_ui.dart';

/// أيقونات مرسومة يدوياً على شبكة 24: نفس السمك والأطراف. الاتجاهية تنعكس في RTL.
enum AppIconData {
  home,
  list,
  settings,
  add,
  check,
  search,
  back,
  chevron,
  close,
  bell,
  download,
  devices,
  share,
  copy,
  eye,
  eyeOff,
  qr,
  play,
  stop,
  wifi,
  phone,
}

class AppIcon extends StatelessWidget {
  const AppIcon(this.icon, {super.key, this.size = 24, this.color, this.semanticLabel});

  final AppIconData icon;
  final double size;
  final Color? color;
  final String? semanticLabel;

  static bool _directional(AppIconData i) =>
      i == AppIconData.back || i == AppIconData.chevron || i == AppIconData.share;

  @override
  Widget build(BuildContext context) {
    final c = color ?? IconTheme.of(context).color ?? Theme.of(context).colorScheme.onSurface;
    final rtl = Directionality.of(context) == TextDirection.rtl;
    Widget paint = CustomPaint(size: Size.square(size), painter: _IconPainter(icon, c));
    if (rtl && _directional(icon)) {
      paint = Transform.flip(flipX: true, child: paint);
    }
    return Semantics(
      label: semanticLabel,
      image: true,
      excludeSemantics: semanticLabel != null,
      child: SizedBox.square(dimension: size, child: paint),
    );
  }
}

class _IconPainter extends CustomPainter {
  _IconPainter(this.icon, this.color);

  final AppIconData icon;
  final Color color;

  @override
  void paint(Canvas canvas, Size size) {
    final s = size.width / 24;
    canvas.scale(s);
    final p = Paint()
      ..color = color
      ..style = PaintingStyle.stroke
      ..strokeWidth = 1.8
      ..strokeCap = StrokeCap.round
      ..strokeJoin = StrokeJoin.round;
    final fill = Paint()
      ..color = color
      ..style = PaintingStyle.fill;
    _draw(canvas, icon, p, fill);
  }

  static void _draw(Canvas canvas, AppIconData i, Paint p, Paint fill) {
    switch (i) {
      case AppIconData.home:
        canvas.drawPath(
            Path()
              ..moveTo(4, 11)
              ..lineTo(12, 4)
              ..lineTo(20, 11)
              ..moveTo(6, 10)
              ..lineTo(6, 20)
              ..lineTo(18, 20)
              ..lineTo(18, 10)
              ..moveTo(10, 20)
              ..lineTo(10, 14)
              ..lineTo(14, 14)
              ..lineTo(14, 20),
            p);
      case AppIconData.list:
        canvas.drawPath(
            Path()
              ..moveTo(9, 7)
              ..lineTo(20, 7)
              ..moveTo(9, 12)
              ..lineTo(20, 12)
              ..moveTo(9, 17)
              ..lineTo(20, 17)
              ..moveTo(4.5, 7)
              ..lineTo(5.5, 7)
              ..moveTo(4.5, 12)
              ..lineTo(5.5, 12)
              ..moveTo(4.5, 17)
              ..lineTo(5.5, 17),
            p);
      case AppIconData.settings:
        canvas.drawPath(
            Path()
              ..addOval(Rect.fromCircle(center: const Offset(12, 12), radius: 3))
              ..moveTo(12, 3)
              ..lineTo(12, 6)
              ..moveTo(12, 18)
              ..lineTo(12, 21)
              ..moveTo(3, 12)
              ..lineTo(6, 12)
              ..moveTo(18, 12)
              ..lineTo(21, 12)
              ..moveTo(5.6, 5.6)
              ..lineTo(7.8, 7.8)
              ..moveTo(16.2, 16.2)
              ..lineTo(18.4, 18.4)
              ..moveTo(5.6, 18.4)
              ..lineTo(7.8, 16.2)
              ..moveTo(16.2, 7.8)
              ..lineTo(18.4, 5.6),
            p);
      case AppIconData.add:
        canvas.drawPath(
            Path()
              ..moveTo(12, 5)
              ..lineTo(12, 19)
              ..moveTo(5, 12)
              ..lineTo(19, 12),
            p);
      case AppIconData.check:
        canvas.drawPath(
            Path()
              ..moveTo(5, 12.5)
              ..lineTo(10, 17.5)
              ..lineTo(19, 7),
            p);
      case AppIconData.search:
        canvas.drawPath(
            Path()
              ..addOval(Rect.fromCircle(center: const Offset(11, 11), radius: 6.5))
              ..moveTo(16, 16)
              ..lineTo(20, 20),
            p);
      case AppIconData.back:
        canvas.drawPath(
            Path()
              ..moveTo(20, 12)
              ..lineTo(5, 12)
              ..moveTo(11, 6)
              ..lineTo(5, 12)
              ..lineTo(11, 18),
            p);
      case AppIconData.chevron:
        canvas.drawPath(
            Path()
              ..moveTo(9, 6)
              ..lineTo(15, 12)
              ..lineTo(9, 18),
            p);
      case AppIconData.close:
        canvas.drawPath(
            Path()
              ..moveTo(6, 6)
              ..lineTo(18, 18)
              ..moveTo(18, 6)
              ..lineTo(6, 18),
            p);
      case AppIconData.bell:
        canvas.drawPath(
            Path()
              ..moveTo(6, 16)
              ..lineTo(6, 11)
              ..cubicTo(6, 7.5, 8.5, 5, 12, 5)
              ..cubicTo(15.5, 5, 18, 7.5, 18, 11)
              ..lineTo(18, 16)
              ..lineTo(20, 18)
              ..lineTo(4, 18)
              ..close()
              ..moveTo(10, 20.5)
              ..lineTo(14, 20.5),
            p);
      case AppIconData.download:
        canvas.drawPath(
            Path()
              ..moveTo(12, 4)
              ..lineTo(12, 15)
              ..moveTo(7, 10.5)
              ..lineTo(12, 15.5)
              ..lineTo(17, 10.5)
              ..moveTo(5, 20)
              ..lineTo(19, 20),
            p);
      case AppIconData.devices:
        // جوال + جوال صغير خلفه
        canvas.drawPath(
            Path()
              ..addRRect(RRect.fromRectAndRadius(const Rect.fromLTWH(4, 5, 10, 15), const Radius.circular(2.4)))
              ..moveTo(7.5, 17.5)
              ..lineTo(10.5, 17.5),
            p);
        canvas.drawPath(
            Path()
              ..addRRect(RRect.fromRectAndRadius(const Rect.fromLTWH(15, 9, 5.5, 10), const Radius.circular(1.6))),
            p);
      case AppIconData.share:
        // عقدة تبثّ لعقدتين (مشاركة)
        canvas.drawPath(
            Path()
              ..moveTo(8, 12)
              ..lineTo(16, 7)
              ..moveTo(8, 12)
              ..lineTo(16, 17),
            p);
        for (final o in const [Offset(6, 12), Offset(18, 6), Offset(18, 18)]) {
          canvas.drawCircle(o, 2.4, fill);
        }
      case AppIconData.copy:
        canvas.drawPath(
            Path()
              ..addRRect(RRect.fromRectAndRadius(const Rect.fromLTWH(8, 8, 11, 12), const Radius.circular(2.2)))
              ..moveTo(5, 16)
              ..lineTo(5, 5)
              ..lineTo(15, 5),
            p);
      case AppIconData.eye:
        canvas.drawPath(
            Path()
              ..moveTo(2, 12)
              ..cubicTo(5, 6.5, 19, 6.5, 22, 12)
              ..cubicTo(19, 17.5, 5, 17.5, 2, 12)
              ..close(),
            p);
        canvas.drawCircle(const Offset(12, 12), 2.8, p);
      case AppIconData.eyeOff:
        canvas.drawPath(
            Path()
              ..moveTo(3, 12)
              ..cubicTo(5.5, 7.5, 10, 6, 12, 6)
              ..cubicTo(14, 6, 18.5, 7.5, 21, 12)
              ..moveTo(9.3, 9.8)
              ..cubicTo(8.5, 10.4, 8, 11.4, 8, 12.5)
              ..moveTo(4, 4)
              ..lineTo(20, 20),
            p);
      case AppIconData.qr:
        for (final o in const [Offset(4, 4), Offset(14, 4), Offset(4, 14)]) {
          canvas.drawRRect(
              RRect.fromRectAndRadius(Rect.fromLTWH(o.dx, o.dy, 6, 6), const Radius.circular(1.2)), p);
        }
        canvas.drawPath(
            Path()
              ..addRect(const Rect.fromLTWH(14, 14, 2, 2))
              ..addRect(const Rect.fromLTWH(18, 14, 2, 2))
              ..addRect(const Rect.fromLTWH(14, 18, 2, 2))
              ..addRect(const Rect.fromLTWH(18, 18, 2, 2)),
            fill);
      case AppIconData.play:
        canvas.drawPath(
            Path()
              ..moveTo(8, 6)
              ..lineTo(18, 12)
              ..lineTo(8, 18)
              ..close(),
            fill);
      case AppIconData.stop:
        canvas.drawRRect(
            RRect.fromRectAndRadius(const Rect.fromLTWH(7, 7, 10, 10), const Radius.circular(2.4)), fill);
      case AppIconData.wifi:
        canvas.drawPath(
            Path()
              ..moveTo(4, 9)
              ..cubicTo(9, 4.5, 15, 4.5, 20, 9)
              ..moveTo(7, 12.5)
              ..cubicTo(10, 9.8, 14, 9.8, 17, 12.5),
            p);
        canvas.drawCircle(const Offset(12, 17), 1.6, fill);
      case AppIconData.phone:
        canvas.drawPath(
            Path()
              ..addRRect(RRect.fromRectAndRadius(const Rect.fromLTWH(7, 3, 10, 18), const Radius.circular(2.6)))
              ..moveTo(10.5, 18)
              ..lineTo(13.5, 18),
            p);
    }
  }

  @override
  bool shouldRepaint(_IconPainter old) => old.icon != icon || old.color != color;
}
